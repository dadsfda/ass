import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import App from "./App";
import {
  WORKBENCH_LAYOUT_COLUMNS
} from "../features/workbench/AssistantWorkbenchPage";
import { COMPOSER_ROWS } from "../features/workbench/components/Composer";
import { CHATGPT_TEXT_SCALE } from "../features/workbench/uiTokens";

function createSseResponse(
  events: Array<{ event: string; data: Record<string, unknown> }>
) {
  const payload = events
    .map(({ event, data }) => `event:${event}\ndata:${JSON.stringify(data)}\n\n`)
    .join("");

  return {
    ok: true,
    body: new ReadableStream({
      start(controller) {
        controller.enqueue(new TextEncoder().encode(payload));
        controller.close();
      }
    }),
    text: async () => payload
  };
}

describe("assistant workbench", () => {
  beforeEach(() => {
    vi.stubGlobal(
      "fetch",
      vi.fn((input: RequestInfo | URL) => {
        if (String(input) === "/api/rag/documents") {
          return Promise.resolve({
            ok: true,
            text: async () => "[]"
          });
        }

        if (String(input) === "/api/chat/sessions") {
          return Promise.resolve({
            ok: true,
            text: async () => "[]"
          });
        }

        return Promise.resolve(
          createSseResponse([
            { event: "delta", data: { content: "已收到你的请求" } },
            { event: "done", data: { conversationId: "conversation-1" } }
          ])
        );
      })
    );
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it("renders the redesigned secretary workbench layout", () => {
    render(<App />);

    expect(screen.getByText("AI 智能秘书")).toBeInTheDocument();
    expect(screen.getByText("上午好，张明")).toBeInTheDocument();
    expect(screen.getByText("任务计划")).toBeInTheDocument();
    expect(screen.getByText("工具状态")).toBeInTheDocument();
    expect(screen.queryByText("常用工具")).not.toBeInTheDocument();
    expect(screen.getByText("知识库")).toBeInTheDocument();
    expect(screen.getByText("最近文件")).toBeInTheDocument();
  });

  it("keeps the composer at the bottom and shows quick prompts", () => {
    render(<App />);

    expect(screen.getByPlaceholderText("输入你的任务或问题")).toBeInTheDocument();
    expect(screen.getByText("帮我写一份产品需求文档")).toBeInTheDocument();
  });

  it("submits quick prompts directly", async () => {
    const user = userEvent.setup();
    const fetchMock = vi.mocked(fetch);
    render(<App />);

    await user.click(screen.getByRole("button", { name: "帮我写一份产品需求文档" }));

    await waitFor(() => {
      expect(
        fetchMock.mock.calls.filter(([url]) => String(url) === "/api/chat/dispatch/stream")
      ).toHaveLength(1);
    });
    expect(within(screen.getByTestId("chat-scroll-region")).getByText("帮我写一份产品需求文档")).toBeInTheDocument();
  });

  it("uses a chat-first layout and a more compact composer", () => {
    render(<App />);

    expect(WORKBENCH_LAYOUT_COLUMNS.left).toBe(220);
    expect(WORKBENCH_LAYOUT_COLUMNS.right).toBe(256);
    expect(screen.getByLabelText("输入你的任务或问题")).toHaveAttribute("rows", String(COMPOSER_ROWS));
    expect(COMPOSER_ROWS).toBe(3);
  });

  it("uses a smaller ChatGPT-like text scale", () => {
    render(<App />);

    expect(CHATGPT_TEXT_SCALE.base).toBe(16);
    expect(CHATGPT_TEXT_SCALE.message).toBe(15);
    expect(CHATGPT_TEXT_SCALE.composer).toBe(16);
    expect(CHATGPT_TEXT_SCALE.meta).toBe(13);
    expect(CHATGPT_TEXT_SCALE.label).toBe(13);
  });

  it("renders prototype-style three-column layout", () => {
    render(<App />);

    expect(screen.getByText("AI 智能秘书")).toBeInTheDocument();
    expect(screen.getByText("你的任务型智能助手")).toBeInTheDocument();
    expect(screen.getByText("上午好，张明")).toBeInTheDocument();
    expect(screen.getByText("当前由 通用秘书 为你协作处理任务")).toBeInTheDocument();
    expect(screen.getByText("理解需求")).toBeInTheDocument();
    expect(screen.getByText("任务计划")).toBeInTheDocument();
    expect(screen.getByText("知识库")).toBeInTheDocument();
  });

  it("renders secretary list, chat area and bottom composer", () => {
    render(<App />);

    expect(screen.queryByText("常用场景")).not.toBeInTheDocument();
    expect(screen.getByText("通用秘书")).toBeInTheDocument();
    expect(screen.getByText("文档秘书")).toBeInTheDocument();
    expect(screen.getByText("主秘书已准备就绪")).toBeInTheDocument();
    expect(screen.getByLabelText("输入你的任务或问题")).toBeInTheDocument();
    expect(screen.getByTestId("chat-scroll-region")).toBeInTheDocument();
    expect(screen.getByTestId("composer-dock")).toBeInTheDocument();
  });

  it("shows planning and status messages for complex dispatch tasks", async () => {
    const user = userEvent.setup();
    vi.stubGlobal(
      "fetch",
      vi.fn().mockResolvedValue(
        createSseResponse([
          { event: "plan", data: { content: "我将按以下步骤处理：先检索，再整理结果。" } },
          {
            event: "status",
            data: { content: "正在检索资料", phase: "knowledge", status: "running" }
          },
          { event: "delta", data: { content: "已整理好结果。" } },
          { event: "done", data: { conversationId: "conversation-plan" } }
        ])
      )
    );
    render(<App />);

    const input = screen.getByLabelText("输入你的任务或问题");
    await user.type(input, "帮我整理武汉天气");
    await user.keyboard("{Enter}");

    await waitFor(() => {
      expect(screen.getByText("我将按以下步骤处理：先检索，再整理结果。")).toBeInTheDocument();
    });
    expect(screen.getByText("正在检索资料")).toBeInTheDocument();
    expect(screen.getByText("已整理好结果。")).toBeInTheDocument();
  });

  it("renders the final markdown document after complex task execution", async () => {
    const user = userEvent.setup();
    vi.stubGlobal(
      "fetch",
      vi.fn().mockResolvedValue(
        createSseResponse([
          { event: "plan", data: { content: "我将按以下步骤处理：先检索，再整理文档。" } },
          {
            event: "status",
            data: { content: "文档生成中", phase: "document", status: "running" }
          },
          {
            event: "document",
            data: { content: "# 武汉天气简报\n\n- 今日多云\n- 适合出行" }
          },
          { event: "done", data: { conversationId: "conversation-doc" } }
        ])
      )
    );

    render(<App />);

    const input = screen.getByLabelText("输入你的任务或问题");
    await user.type(input, "帮我输出武汉天气简报");
    await user.keyboard("{Enter}");

    const assistantCards = await screen.findAllByText("AI 秘书");
    const latestAssistantCard = assistantCards.at(-1)?.closest("article");

    expect(latestAssistantCard).not.toBeNull();

    const card = within(latestAssistantCard as HTMLElement);
    expect(card.getByRole("heading", { level: 1, name: "武汉天气简报" })).toBeInTheDocument();
    expect(card.getByText("今日多云")).toBeInTheDocument();
    expect(card.getByText("适合出行")).toBeInTheDocument();
  });

  it("hides the welcome hero after the first message is sent", async () => {
    const user = userEvent.setup();
    render(<App />);

    expect(screen.getByText("上午好，张明")).toBeInTheDocument();
    expect(screen.getByText("当前由 通用秘书 为你协作处理任务")).toBeInTheDocument();

    const input = screen.getByLabelText("输入你的任务或问题");
    await user.type(input, "你好");
    await user.keyboard("{Enter}");

    await waitFor(() => {
      expect(screen.queryByText("上午好，张明")).not.toBeInTheDocument();
    });
    expect(screen.queryByText("当前由 通用秘书 为你协作处理任务")).not.toBeInTheDocument();
  });

  it("allows typing in the fixed bottom composer", async () => {
    const user = userEvent.setup();
    render(<App />);

    const input = screen.getByLabelText("输入你的任务或问题");
    await user.type(input, "请帮我生成销售复盘报告");

    expect(input).toHaveValue("请帮我生成销售复盘报告");
  });

  it("submits when pressing enter and clears the composer", async () => {
    const user = userEvent.setup();
    const fetchMock = vi.mocked(fetch);
    render(<App />);

    const input = screen.getByLabelText("输入你的任务或问题");
    await user.type(input, "请总结本周工作");
    await user.keyboard("{Enter}");

    await waitFor(() => {
      expect(
        fetchMock.mock.calls.filter(([url]) => String(url) === "/api/chat/dispatch/stream")
      ).toHaveLength(1);
    });

    expect(input).toHaveValue("");
    expect(screen.getByText("请总结本周工作")).toBeInTheDocument();
  });

  it("clears the composer immediately after sending even if the request is pending", async () => {
    const user = userEvent.setup();
    let resolveResponse: (() => void) | undefined;

    vi.stubGlobal(
      "fetch",
      vi.fn().mockReturnValue(
        new Promise((resolve) => {
          resolveResponse = () =>
            resolve(
              createSseResponse([
                { event: "delta", data: { content: "处理中" } },
                { event: "done", data: { conversationId: "conversation-2" } }
              ])
            );
        })
      )
    );

    render(<App />);

    const input = screen.getByLabelText("输入你的任务或问题");
    await user.type(input, "这是一条会延迟返回的消息");
    await user.keyboard("{Enter}");

    expect(input).toHaveValue("");

    if (resolveResponse) {
      resolveResponse();
    }
    await waitFor(() => {
      expect(screen.getByText("处理中")).toBeInTheDocument();
    });
  });

  it("starts a new empty session from the sidebar", async () => {
    const user = userEvent.setup();
    render(<App />);

    const input = screen.getByLabelText("输入你的任务或问题");
    await user.type(input, "先记录一句话");
    await user.keyboard("{Enter}");

    await screen.findByText("已收到你的请求");
    await user.click(screen.getByRole("button", { name: "新建" }));

    expect(screen.getByText("上午好，张明")).toBeInTheDocument();
    expect(screen.queryByText("先记录一句话")).not.toBeInTheDocument();
  });

  it("inserts a newline with shift enter instead of submitting", async () => {
    const user = userEvent.setup();
    const fetchMock = vi.mocked(fetch);
    render(<App />);

    const input = screen.getByLabelText("输入你的任务或问题");
    await user.type(input, "第一行");
    await user.keyboard("{Shift>}{Enter}{/Shift}");
    await user.type(input, "第二行");

    expect(input).toHaveValue("第一行\n第二行");
    expect(
      fetchMock.mock.calls.filter(([url]) => String(url) === "/api/chat/dispatch/stream")
    ).toHaveLength(0);
  });

  it("scrolls to the latest message after a new reply arrives", async () => {
    const user = userEvent.setup();
    const scrollIntoView = vi.fn();
    Object.defineProperty(HTMLElement.prototype, "scrollIntoView", {
      configurable: true,
      value: scrollIntoView
    });

    render(<App />);
    scrollIntoView.mockClear();

    const input = screen.getByLabelText("输入你的任务或问题");
    await user.type(input, "帮我跟进这条消息");
    await user.keyboard("{Enter}");

    await waitFor(() => {
      expect(screen.getByText("已收到你的请求")).toBeInTheDocument();
    });

    expect(scrollIntoView).toHaveBeenCalled();
  });

  it("renders assistant replies as markdown", async () => {
    const user = userEvent.setup();

    vi.stubGlobal(
      "fetch",
      vi.fn().mockResolvedValue(
        createSseResponse([
          {
            event: "delta",
            data: {
              content:
                "## 分析结果\n\n- 趋势稳定\n- 建议跟进\n\n```ts\nconsole.log('ok')\n```"
            }
          },
          { event: "done", data: { conversationId: "conversation-3" } }
        ])
      )
    );

    render(<App />);

    const input = screen.getByLabelText("输入你的任务或问题");
    await user.type(input, "给我一份分析");
    await user.keyboard("{Enter}");

    const assistantCards = await screen.findAllByText("AI 秘书");
    const latestAssistantCard = assistantCards.at(-1)?.closest("article");

    expect(latestAssistantCard).not.toBeNull();

    const card = within(latestAssistantCard as HTMLElement);
    expect(card.getByRole("heading", { level: 2, name: "分析结果" })).toBeInTheDocument();
    expect(card.getByText("趋势稳定")).toBeInTheDocument();
    expect(card.getByText("建议跟进")).toBeInTheDocument();
    expect(card.getByText("ts")).toBeInTheDocument();
  });
});
