import { act, renderHook } from "@testing-library/react";
import { vi } from "vitest";
import type { ChatStreamHandlers } from "./types";
import { useWorkbenchState } from "./useWorkbenchState";

describe("useWorkbenchState", () => {
  it("exposes fixed secretary entries and right-rail product data", () => {
    const { result } = renderHook(() => useWorkbenchState());

    expect(result.current.secretaries.map((item) => item.name)).toEqual([
      "通用秘书",
      "会议秘书",
      "文档秘书",
      "数据分析秘书",
      "市场调研秘书",
      "项目秘书"
    ]);
    expect(result.current.commonTools.some((tool) => tool.name === "网页抓取")).toBe(true);
    expect(result.current.knowledgeLibraries.some((item) => item.name === "产品文档库")).toBe(true);
    expect(result.current.recentFiles.length).toBeGreaterThan(0);
  });

  it("does not expose stale year-specific demo labels", () => {
    const { result } = renderHook(() => useWorkbenchState());

    expect(result.current.recentFiles.some((item) => item.name.includes("2024"))).toBe(false);
    expect(result.current.knowledgeSources.some((item) => item.title.includes("2024"))).toBe(false);
  });

  it("streams assistant replies into the latest placeholder message", async () => {
    const api = {
      dispatchChat: vi.fn(),
      sendChat: vi.fn(),
      sendRagChat: vi.fn(),
      sendToolChat: vi.fn(),
      uploadRagDocument: vi.fn(),
      streamDispatchChat: vi.fn(async (_payload, handlers) => {
        handlers.onPlan("我将按以下步骤处理：先检索资料，再整理结果。");
        handlers.onStatus({
          content: "正在检索资料",
          phase: "knowledge",
          status: "running"
        });
        handlers.onDelta("第一段");
        handlers.onDelta("第二段");
        handlers.onDone({ conversationId: "c-stream" });
      }),
      streamChat: vi.fn(),
      streamRagChat: vi.fn(),
      streamToolChat: vi.fn()
    };

    const { result } = renderHook(() => useWorkbenchState(api as never));

    await act(async () => {
      await result.current.submit("请开始流式回复", "dispatch");
    });

    expect(result.current.conversationId).toBe("c-stream");
    expect(result.current.connectionStatus).toBe("后端已连接");
    expect(result.current.messages).toHaveLength(4);
    expect(result.current.messages[0]?.content).toBe("请开始流式回复");
    expect(result.current.messages[1]?.messageType).toBe("plan");
    expect(result.current.messages[2]?.messageType).toBe("status");
    expect(result.current.messages[3]?.content).toBe("第一段第二段");
    expect(result.current.messages[3]?.role).toBe("assistant");
    expect(result.current.latestStatusMessage).toBe("最近一次联调：主秘书已返回结果");
    expect(result.current.selectedSecretary).toBe("项目秘书");
  });

  it("attaches streamed rag sources to the assistant reply", async () => {
    const api = {
      dispatchChat: vi.fn(),
      sendChat: vi.fn(),
      sendRagChat: vi.fn(),
      sendToolChat: vi.fn(),
      uploadRagDocument: vi.fn(),
      streamDispatchChat: vi.fn(),
      streamChat: vi.fn(),
      streamRagChat: vi.fn(async (_payload, handlers) => {
        handlers.onDelta("RAG 是检索增强生成。");
        handlers.onSources([
          {
            documentId: "doc-1",
            fileName: "assistant.md",
            chunkIndex: 0,
            snippet: "RAG 是检索增强生成"
          }
        ]);
        handlers.onDone({ conversationId: "rag-stream" });
      }),
      streamToolChat: vi.fn()
    };

    const { result } = renderHook(() => useWorkbenchState(api as never));

    await act(async () => {
      await result.current.submit("什么是 RAG", "rag");
    });

    expect(result.current.messages.at(-1)?.content).toBe("RAG 是检索增强生成。");
    expect(result.current.messages.at(-1)?.sources?.[0]?.fileName).toBe("assistant.md");
  });

  it("shows a temporary thinking status before the first streamed reply arrives", async () => {
    let finishStream: (() => void) | undefined;
    let submitPromise: Promise<void> | undefined;
    const api = {
      dispatchChat: vi.fn(),
      sendChat: vi.fn(),
      sendRagChat: vi.fn(),
      sendToolChat: vi.fn(),
      uploadRagDocument: vi.fn(),
      streamDispatchChat: vi.fn(
        () =>
          new Promise<void>((resolve) => {
            finishStream = () => {
              resolve();
            };
          })
      ),
      streamChat: vi.fn(),
      streamRagChat: vi.fn(),
      streamToolChat: vi.fn()
    };

    const { result } = renderHook(() => useWorkbenchState(api as never));

    act(() => {
      submitPromise = result.current.submit("你好", "dispatch");
    });

    expect(result.current.isSubmitting).toBe(true);
    expect(result.current.latestStatusMessage).toBe("主秘书正在处理中");
    expect(result.current.messages).toHaveLength(2);
    expect(result.current.messages[1]?.messageType).toBe("status");
    expect(result.current.messages[1]?.content).toBe("主秘书正在思考...");

    await act(async () => {
      finishStream?.();
      await submitPromise;
    });
  });

  it("renders final markdown document as the last assistant reply for complex tasks", async () => {
    const api = {
      dispatchChat: vi.fn(),
      sendChat: vi.fn(),
      sendRagChat: vi.fn(),
      sendToolChat: vi.fn(),
      uploadRagDocument: vi.fn(),
      streamDispatchChat: vi.fn(async (_payload, handlers) => {
        handlers.onPlan("我将按以下步骤处理：先检索资料，再输出文档。");
        handlers.onStatus({
          content: "文档生成中",
          phase: "document",
          status: "running"
        });
        handlers.onDocument("# 市场调研报告\n\n- 重点一\n- 重点二");
        handlers.onDone({ conversationId: "c-doc" });
      }),
      streamChat: vi.fn(),
      streamRagChat: vi.fn(),
      streamToolChat: vi.fn()
    };

    const { result } = renderHook(() => useWorkbenchState(api as never));

    await act(async () => {
      await result.current.submit("帮我输出调研报告", "dispatch");
    });

    expect(result.current.conversationId).toBe("c-doc");
    expect(result.current.messages.at(-1)?.role).toBe("assistant");
    expect(result.current.messages.at(-1)?.content).toContain("# 市场调研报告");
    expect(result.current.outputPreview?.summary).toContain("市场调研报告");
  });

  it("updates task status, flow and preview from dispatch status events", async () => {
    const api = {
      dispatchChat: vi.fn(),
      sendChat: vi.fn(),
      sendRagChat: vi.fn(),
      sendToolChat: vi.fn(),
      uploadRagDocument: vi.fn(),
      streamDispatchChat: vi.fn(async (_payload, handlers) => {
        handlers.onPlan("我将按以下步骤处理：先理解需求，再调用工具。");
        handlers.onStatus({
          content: "网页搜索调用中",
          phase: "tool",
          status: "running"
        });
        handlers.onStatus({
          content: "网页搜索已完成",
          phase: "tool",
          status: "success"
        });
        handlers.onDelta("武汉今天天气多云，适合出行。");
        handlers.onDone({ conversationId: "c-2" });
      }),
      streamChat: vi.fn(),
      streamRagChat: vi.fn(),
      streamToolChat: vi.fn()
    };

    const { result } = renderHook(() => useWorkbenchState(api as never));

    await act(async () => {
      await result.current.submit("生成销售复盘报告", "dispatch");
    });

    expect(result.current.selectedSecretary).toBe("项目秘书");
    expect(result.current.connectionStatus).toBe("后端已连接");
    expect(result.current.toolStatuses[0]?.name).toBe("工具调用");
    expect(result.current.toolStatuses[0]?.status).toBe("success");
    expect(result.current.outputPreview?.summary).toContain("武汉今天天气");
    expect(result.current.taskFlowSteps.some((step) => step.status === "success")).toBe(true);
    expect(result.current.taskPlans[0]?.status).toBe("success");
  });

  it("updates tool statuses from structured tool status events", async () => {
    const api = {
      dispatchChat: vi.fn(),
      sendChat: vi.fn(),
      sendRagChat: vi.fn(),
      sendToolChat: vi.fn(),
      uploadRagDocument: vi.fn(),
      streamDispatchChat: vi.fn(async (_payload, handlers) => {
        handlers.onStatus({
          content: "网页搜索工具调用完成",
          phase: "tool",
          status: "success",
          toolName: "网页搜索",
          durationMs: 120,
          errorMessage: null
        });
        handlers.onDelta("搜索完成。");
        handlers.onDone({ conversationId: "tool-success" });
      }),
      streamChat: vi.fn(),
      streamRagChat: vi.fn(),
      streamToolChat: vi.fn()
    };

    const { result } = renderHook(() => useWorkbenchState(api as never));

    await act(async () => {
      await result.current.submit("搜索并整理", "dispatch");
    });

    expect(result.current.toolStatuses[0]).toMatchObject({
      name: "网页搜索",
      status: "success",
      durationMs: 120,
      errorMessage: null
    });
    expect(result.current.taskPlans[0]?.status).toBe("success");
  });

  it("preserves round and actionType from status event payloads", async () => {
    const api = {
      dispatchChat: vi.fn(),
      sendChat: vi.fn(),
      sendRagChat: vi.fn(),
      sendToolChat: vi.fn(),
      uploadRagDocument: vi.fn(),
      streamDispatchChat: vi.fn(async (_payload, handlers) => {
        handlers.onStatus({
          content: "第 1 轮执行 RAG",
          phase: "knowledge",
          status: "running",
          round: 1,
          actionType: "RAG",
          observationStatus: null
        });
        handlers.onDone({ conversationId: "round-status" });
      }),
      streamChat: vi.fn(),
      streamRagChat: vi.fn(),
      streamToolChat: vi.fn()
    };

    const { result } = renderHook(() => useWorkbenchState(api as never));

    await act(async () => {
      await result.current.submit("分析 agent 设计", "dispatch");
    });

    expect(result.current.toolStatuses[0]?.name).toBe("信息检索");
    expect(result.current.taskPlans[0]?.name).toBe("最近一次联调：主秘书已返回结果");
  });

  it("rewrites generic tool status copy to the real tool name", async () => {
    const api = {
      dispatchChat: vi.fn(),
      sendChat: vi.fn(),
      sendRagChat: vi.fn(),
      sendToolChat: vi.fn(),
      uploadRagDocument: vi.fn(),
      streamDispatchChat: vi.fn(async (_payload, handlers) => {
        handlers.onStatus({
          content: "正在执行 TOOL",
          phase: "tool",
          status: "running",
          toolName: "网页搜索",
          round: 1,
          actionType: "TOOL",
          observationStatus: null
        });
        handlers.onDone({ conversationId: "tool-name-status" });
      }),
      streamChat: vi.fn(),
      streamRagChat: vi.fn(),
      streamToolChat: vi.fn()
    };

    const { result } = renderHook(() => useWorkbenchState(api as never));

    await act(async () => {
      await result.current.submit("搜索一下", "dispatch");
    });

    const statusMessage = result.current.messages.find((message) => message.messageType === "status");
    expect(statusMessage?.content).toBe("正在执行 网页搜索");
    expect(result.current.toolStatuses[0]?.name).toBe("网页搜索");
  });

  it("keeps failed tool status details from structured status events", async () => {
    const api = {
      dispatchChat: vi.fn(),
      sendChat: vi.fn(),
      sendRagChat: vi.fn(),
      sendToolChat: vi.fn(),
      uploadRagDocument: vi.fn(),
      streamDispatchChat: vi.fn(async (_payload, handlers) => {
        handlers.onStatus({
          content: "网页搜索工具调用失败",
          phase: "tool",
          status: "failed",
          toolName: "网页搜索",
          durationMs: 90,
          errorMessage: "搜索服务暂不可用"
        });
        handlers.onDone({ conversationId: "tool-failed" });
      }),
      streamChat: vi.fn(),
      streamRagChat: vi.fn(),
      streamToolChat: vi.fn()
    };

    const { result } = renderHook(() => useWorkbenchState(api as never));

    await act(async () => {
      await result.current.submit("搜索并整理", "dispatch");
    });

    expect(result.current.toolStatuses[0]).toMatchObject({
      name: "网页搜索",
      status: "failed",
      durationMs: 90,
      errorMessage: "搜索服务暂不可用"
    });
    expect(result.current.latestStatusMessage).toBe("网页搜索失败");
  });

  it("keeps only dispatch as the active manual mode", () => {
    const { result } = renderHook(() => useWorkbenchState());

    expect(result.current.currentMode).toBe("dispatch");
  });

  it("resets conversation state when clearing", async () => {
    const api = {
      dispatchChat: vi.fn(),
      sendChat: vi.fn(),
      sendRagChat: vi.fn(),
      sendToolChat: vi.fn(),
      uploadRagDocument: vi.fn(),
      streamDispatchChat: vi.fn(async (_payload, handlers) => {
        handlers.onDelta("好的，开始处理。");
        handlers.onDone({ conversationId: "c-clear" });
      }),
      streamChat: vi.fn(),
      streamRagChat: vi.fn(),
      streamToolChat: vi.fn()
    };

    const { result } = renderHook(() => useWorkbenchState(api as never));

    await act(async () => {
      await result.current.submit("你好", "dispatch");
    });

    act(() => {
      result.current.clearConversation();
    });

    expect(result.current.messages).toEqual([]);
    expect(result.current.currentMode).toBe("dispatch");
    expect(result.current.connectionStatus).toBe("后端待验证");
  });

  it("starts a distinct backend conversation after clearing", async () => {
    const submittedConversationIds: string[] = [];
    const api = {
      dispatchChat: vi.fn(),
      sendChat: vi.fn(),
      sendRagChat: vi.fn(),
      sendToolChat: vi.fn(),
      uploadRagDocument: vi.fn(),
      streamDispatchChat: vi.fn(async (payload, handlers) => {
        submittedConversationIds.push(payload.conversationId);
        handlers.onDelta("好的");
        handlers.onDone({ conversationId: payload.conversationId });
      }),
      streamChat: vi.fn(),
      streamRagChat: vi.fn(),
      streamToolChat: vi.fn()
    };

    const { result } = renderHook(() => useWorkbenchState(api as never));

    await act(async () => {
      await result.current.submit("第一轮", "dispatch");
    });
    act(() => {
      result.current.clearConversation();
    });
    await act(async () => {
      await result.current.submit("第二轮", "dispatch");
    });

    expect(submittedConversationIds[0]).toBeTruthy();
    expect(submittedConversationIds[1]).toBeTruthy();
    expect(submittedConversationIds[1]).not.toBe(submittedConversationIds[0]);
  });

  it("ignores stale stream events after clearing the conversation", async () => {
    let streamHandlers: ChatStreamHandlers | undefined;
    let finishStream: (() => void) | undefined;
    let submitPromise: Promise<void> | undefined;
    const apiStub = {
      dispatchChat: vi.fn(),
      sendChat: vi.fn(),
      sendRagChat: vi.fn(),
      sendToolChat: vi.fn(),
      uploadRagDocument: vi.fn(),
      streamDispatchChat: vi.fn((_payload, handlers) => {
        streamHandlers = handlers;
        return new Promise<void>((resolve) => {
          finishStream = resolve;
        });
      }),
      streamChat: vi.fn(),
      streamRagChat: vi.fn(),
      streamToolChat: vi.fn()
    };

    const { result } = renderHook(() => useWorkbenchState(apiStub as never));

    act(() => {
      submitPromise = result.current.submit("旧会话问题", "dispatch");
    });
    act(() => {
      result.current.clearConversation();
    });
    await act(async () => {
      streamHandlers?.onDelta("旧会话回复", "old-session");
      streamHandlers?.onDone({ conversationId: "old-session" });
      finishStream?.();
      await submitPromise;
    });

    expect(result.current.messages).toEqual([]);
    expect(result.current.conversationId).toBe("");
  });

  it("indexes uploaded rag documents into right rail state", async () => {
    const api = {
      dispatchChat: vi.fn(),
      sendChat: vi.fn(),
      sendRagChat: vi.fn(),
      sendToolChat: vi.fn(),
      uploadRagDocument: vi.fn(async () => ({
        documentId: "doc-1",
        fileName: "assistant.md",
        fileType: "md",
        chunkCount: 2,
        status: "indexed"
      })),
      streamDispatchChat: vi.fn(),
      streamChat: vi.fn(),
      streamRagChat: vi.fn(),
      streamToolChat: vi.fn()
    };

    const { result } = renderHook(() => useWorkbenchState(api as never));
    const file = new File(["# 智能秘书"], "assistant.md", { type: "text/markdown" });

    await act(async () => {
      await result.current.uploadDocument(file);
    });

    expect(api.uploadRagDocument).toHaveBeenCalledWith(file);
    expect(result.current.knowledgeSources[0]?.title).toBe("assistant.md");
    expect(result.current.recentFiles[0]?.name).toBe("assistant.md");
    expect(result.current.latestStatusMessage).toBe("文档 assistant.md 已进入全局知识库");
  });

  it("loads persisted rag documents into right rail state", async () => {
    const api = {
      dispatchChat: vi.fn(),
      sendChat: vi.fn(),
      sendRagChat: vi.fn(),
      sendToolChat: vi.fn(),
      uploadRagDocument: vi.fn(),
      deleteRagDocument: vi.fn(),
      listRagDocuments: vi.fn(async () => [
        {
          documentId: "doc-1",
          fileName: "assistant.md",
          fileType: "md",
          chunkCount: 2,
          status: "indexed"
        }
      ]),
      streamDispatchChat: vi.fn(),
      streamChat: vi.fn(),
      streamRagChat: vi.fn(),
      streamToolChat: vi.fn()
    };

    const { result } = renderHook(() => useWorkbenchState(api as never));

    await act(async () => {
      await result.current.loadDocuments();
    });

    expect(api.listRagDocuments).toHaveBeenCalled();
    expect(result.current.recentFiles[0]?.name).toBe("assistant.md");
    expect(result.current.knowledgeSources[0]?.title).toBe("assistant.md");
  });

  it("removes uploaded rag documents from right rail state", async () => {
    const api = {
      dispatchChat: vi.fn(),
      sendChat: vi.fn(),
      sendRagChat: vi.fn(),
      sendToolChat: vi.fn(),
      uploadRagDocument: vi.fn(async () => ({
        documentId: "doc-1",
        fileName: "assistant.md",
        fileType: "md",
        chunkCount: 2,
        status: "indexed"
      })),
      deleteRagDocument: vi.fn(async () => undefined),
      streamDispatchChat: vi.fn(),
      streamChat: vi.fn(),
      streamRagChat: vi.fn(),
      streamToolChat: vi.fn()
    };

    const { result } = renderHook(() => useWorkbenchState(api as never));
    const file = new File(["# 智能秘书"], "assistant.md", { type: "text/markdown" });

    await act(async () => {
      await result.current.uploadDocument(file);
    });
    await act(async () => {
      await result.current.deleteDocument("doc-1");
    });

    expect(api.deleteRagDocument).toHaveBeenCalledWith("doc-1");
    expect(result.current.recentFiles.some((item) => item.id === "doc-1")).toBe(false);
    expect(result.current.knowledgeSources.some((item) => item.title === "assistant.md")).toBe(false);
    expect(result.current.latestStatusMessage).toBe("文档 assistant.md 已从全局知识库删除");
  });
});
