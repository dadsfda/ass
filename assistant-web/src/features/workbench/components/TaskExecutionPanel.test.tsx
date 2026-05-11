import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { TaskExecutionPanel } from "./TaskExecutionPanel";

describe("TaskExecutionPanel", () => {
  it("prioritizes the current running action and keeps only short recent updates", () => {
    render(
      <TaskExecutionPanel
        isSubmitting
        taskExecution={null}
        items={[
          {
            name: "理解需求",
            description: "已识别用户正在整理武汉一日游计划",
            status: "success",
            executor: "GENERAL"
          },
          {
            name: "WebSearch",
            description: "正在搜索武汉一日游热门路线和景点预约信息",
            status: "running",
            executor: "TOOL"
          },
          {
            name: "知识整理",
            description: "等待上一步完成后再继续",
            status: "pending",
            executor: "RAG"
          }
        ]}
      />
    );

    expect(screen.getByText("WebSearch 调用中")).toBeInTheDocument();
    expect(screen.getByText("正在检索")).toBeInTheDocument();
    expect(screen.getByText("正在处理当前任务")).toBeInTheDocument();
    expect(screen.queryByText("等待新的执行任务")).not.toBeInTheDocument();
    expect(screen.getByText("最近状态")).toBeInTheDocument();
    expect(screen.getByText("理解需求 已完成")).toBeInTheDocument();
    expect(screen.queryByText("知识整理")).not.toBeInTheDocument();
  });

  it("collapses to a short completion status after the task finishes", () => {
    render(
      <TaskExecutionPanel
        isSubmitting={false}
        taskExecution={{
          conversationId: "c-1",
          taskType: "ANSWER",
          goal: "整理武汉一日游建议",
          success: true,
          steps: [],
          finalDocument: "",
          pdfPath: "",
          summary: "建议先预约黄鹤楼，再安排东湖。"
        }}
        items={[
          {
            name: "知识整理",
            description: "建议先预约黄鹤楼，再安排东湖。",
            status: "success",
            executor: "RAG"
          }
        ]}
      />
    );

    expect(screen.getAllByText("已返回结果")).toHaveLength(2);
    expect(screen.getByText("整理武汉一日游建议")).toBeInTheDocument();
    expect(screen.getByText("知识整理 已完成")).toBeInTheDocument();
  });
});
