import { describe, expect, it, vi, afterEach } from "vitest";
import {
  deleteChatSession,
  deleteRagDocument,
  dispatchChat,
  listChatSessionMessages,
  listChatSessions,
  listRagDocuments,
  streamDispatchChat,
  uploadRagDocument
} from "./assistant";

describe("assistant api", () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it("posts dispatch requests to backend", async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      text: async () => JSON.stringify({ conversationId: "c1", content: "ok" })
    });
    vi.stubGlobal("fetch", fetchMock);

    await dispatchChat({ message: "你好", conversationId: "c1" });

    expect(fetchMock).toHaveBeenCalledWith(
      "/api/chat/dispatch",
      expect.objectContaining({ method: "POST" })
    );
  });

  it("uploads rag documents as multipart form data", async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      text: async () => JSON.stringify({
        documentId: "doc-1",
        fileName: "assistant.md",
        fileType: "md",
        chunkCount: 2,
        status: "indexed"
      })
    });
    vi.stubGlobal("fetch", fetchMock);

    const file = new File(["# 智能秘书"], "assistant.md", { type: "text/markdown" });
    const response = await uploadRagDocument(file);

    expect(response.fileName).toBe("assistant.md");
    expect(fetchMock).toHaveBeenCalledWith(
      "/api/rag/documents",
      expect.objectContaining({
        method: "POST",
        body: expect.any(FormData)
      })
    );
  });

  it("deletes rag documents by document id", async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      text: async () => ""
    });
    vi.stubGlobal("fetch", fetchMock);

    await deleteRagDocument("doc-1");

    expect(fetchMock).toHaveBeenCalledWith(
      "/api/rag/documents/doc-1",
      expect.objectContaining({ method: "DELETE" })
    );
  });

  it("loads persisted rag documents", async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      text: async () => JSON.stringify([
        {
          documentId: "doc-1",
          fileName: "assistant.md",
          fileType: "md",
          chunkCount: 2,
          status: "indexed"
        }
      ])
    });
    vi.stubGlobal("fetch", fetchMock);

    const documents = await listRagDocuments();

    expect(documents[0]?.fileName).toBe("assistant.md");
    expect(fetchMock).toHaveBeenCalledWith(
      "/api/rag/documents",
      expect.objectContaining({ method: "GET" })
    );
  });

  it("loads persisted chat sessions", async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      text: async () => JSON.stringify([
        {
          id: "s1",
          title: "会议纪要",
          status: "active",
          createdAt: "2026-05-03T22:00:00",
          updatedAt: "2026-05-03T22:00:00",
          lastMessageAt: "2026-05-03T22:00:00"
        }
      ])
    });
    vi.stubGlobal("fetch", fetchMock);

    const sessions = await listChatSessions();

    expect(sessions[0]?.title).toBe("会议纪要");
    expect(fetchMock).toHaveBeenCalledWith(
      "/api/chat/sessions",
      expect.objectContaining({ method: "GET" })
    );
  });

  it("loads persisted chat messages", async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      text: async () => JSON.stringify([
        {
          id: 1,
          sessionId: "s1",
          role: "user",
          content: "你好",
          metadataJson: "{}",
          createdAt: "2026-05-03T22:00:00"
        }
      ])
    });
    vi.stubGlobal("fetch", fetchMock);

    const messages = await listChatSessionMessages("s1");

    expect(messages[0]?.content).toBe("你好");
    expect(fetchMock).toHaveBeenCalledWith(
      "/api/chat/sessions/s1/messages",
      expect.objectContaining({ method: "GET" })
    );
  });

  it("deletes chat sessions", async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      text: async () => ""
    });
    vi.stubGlobal("fetch", fetchMock);

    await deleteChatSession("s1");

    expect(fetchMock).toHaveBeenCalledWith(
      "/api/chat/sessions/s1",
      expect.objectContaining({ method: "DELETE" })
    );
  });

  it("passes structured tool status fields from dispatch stream", async () => {
    const payload = [
      "event:status",
      'data:{"kind":"status","content":"网页搜索工具调用完成","phase":"tool","status":"success","toolName":"网页搜索","durationMs":120,"errorMessage":null}',
      "",
      "event:done",
      'data:{"kind":"done","conversationId":"c1"}',
      "",
      ""
    ].join("\n");

    vi.stubGlobal("fetch", vi.fn().mockResolvedValue({
      ok: true,
      body: new ReadableStream({
        start(controller) {
          controller.enqueue(new TextEncoder().encode(payload));
          controller.close();
        }
      })
    }));

    const onStatus = vi.fn();
    await streamDispatchChat(
      { message: "搜索并整理" },
      {
        onPlan: vi.fn(),
        onStatus,
        onDocument: vi.fn(),
        onDelta: vi.fn(),
        onDone: vi.fn(),
        onError: vi.fn()
      }
    );

    expect(onStatus).toHaveBeenCalledWith({
      content: "网页搜索工具调用完成",
      phase: "tool",
      status: "success",
      round: null,
      actionType: null,
      observationStatus: null,
      toolName: "网页搜索",
      durationMs: 120,
      errorMessage: null
    });
  });
});
