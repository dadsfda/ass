import { render, screen } from "@testing-library/react";
import { MessageList } from "./MessageList";
import type { ChatMessage } from "../types";

describe("MessageList", () => {
  it("renders rag source file names under assistant messages", () => {
    const messages: ChatMessage[] = [
      {
        id: "assistant-1",
        role: "assistant",
        mode: "rag",
        content: "RAG 是检索增强生成。",
        createdAt: "2026-05-03T12:00:00.000Z",
        sources: [
          {
            documentId: "doc-1",
            fileName: "assistant.md",
            chunkIndex: 0,
            snippet: "RAG 是检索增强生成"
          }
        ]
      }
    ];

    render(<MessageList messages={messages} />);

    expect(screen.getByText("引用来源 (1)")).toBeInTheDocument();
    expect(screen.getByText("assistant.md")).toBeInTheDocument();
    expect(screen.getByText("片段 0")).toBeInTheDocument();
  });

  it("renders inline source numbers as file names when sources are available", () => {
    const messages: ChatMessage[] = [
      {
        id: "assistant-1",
        role: "assistant",
        mode: "rag",
        content: "ReAct 是常见模式 [来源1]，Harness 负责系统设计 [来源2]。",
        createdAt: "2026-05-03T12:00:00.000Z",
        sources: [
          {
            documentId: "doc-1",
            fileName: "AI-智能体构建-总结.md",
            chunkIndex: 2,
            snippet: "ReAct 是当前最主流模式"
          },
          {
            documentId: "doc-2",
            fileName: "Harness-Engineering-知识总结.md",
            chunkIndex: 1,
            snippet: "Harness 包括六层"
          }
        ]
      }
    ];

    render(<MessageList messages={messages} />);

    expect(screen.getByText(/AI-智能体构建-总结\.md · 片段 2/)).toBeInTheDocument();
    expect(screen.getByText(/Harness-Engineering-知识总结\.md · 片段 1/)).toBeInTheDocument();
  });
});
