import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { TaskFlowHeader } from "./TaskFlowHeader";

describe("TaskFlowHeader", () => {
  it("shows the current active step summary for the live workflow", () => {
    render(
      <TaskFlowHeader
        steps={[
          { id: "step-0", label: "理解需求", status: "success" },
          { id: "step-1", label: "检索信息", status: "active" },
          { id: "step-2", label: "调用工具", status: "idle" },
          { id: "step-3", label: "组织结果", status: "idle" },
          { id: "step-4", label: "生成交付", status: "idle" }
        ]}
      />
    );

    expect(screen.getByText("当前步骤")).toBeInTheDocument();
    expect(screen.getByText("正在检索信息")).toBeInTheDocument();
  });
});
