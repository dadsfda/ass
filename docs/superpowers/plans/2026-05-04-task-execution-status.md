# Task Execution Status Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 让复杂任务通过 SSE 真实展示任务步骤和工具调用状态。

**Architecture:** 沿用现有 `plan/status/document/done/error` 事件协议，只扩展 `status` 事件字段。后端从 `TaskExecutionApplicationService` 发出结构化工具状态，`AssistantOrchestratorService` 转换为 `ChatStreamEvent`，前端解析后更新 `taskPlans`、`toolStatuses` 和 `taskFlowSteps`。

**Tech Stack:** Spring Boot、Reactor Flux、Java record、Vitest、React、TypeScript、CSS Modules。

---

## 执行约束

本项目规则要求未经用户明确确认不得执行 `git commit`。本计划不包含自动提交步骤；每个任务完成后只运行测试并汇报改动，提交需等待用户单独确认。

## 文件结构

- Modify: `assistant-backend/src/main/java/com/example/assistant/domain/chat/ChatStreamEvent.java`
  - 扩展前端统一消费的流式事件字段。
- Modify: `assistant-backend/src/main/java/com/example/assistant/domain/chat/TaskExecutionStreamEvent.java`
  - 扩展任务执行内部流式事件字段。
- Modify: `assistant-backend/src/main/java/com/example/assistant/application/TaskExecutionApplicationService.java`
  - 在工具调用、文档生成、PDF 导出前后发出真实状态和耗时。
- Modify: `assistant-backend/src/main/java/com/example/assistant/application/AssistantOrchestratorService.java`
  - 转换任务事件时保留 `toolName`、`durationMs`、`errorMessage`。
- Test: `assistant-backend/src/test/java/com/example/assistant/application/TaskExecutionApplicationServiceTest.java`
  - 覆盖工具 running/success/failed 状态。
- Test: `assistant-backend/src/test/java/com/example/assistant/application/AssistantOrchestratorServiceTest.java`
  - 覆盖新增字段不丢失。
- Test: `assistant-backend/src/test/java/com/example/assistant/api/ChatControllerTest.java`
  - 覆盖 SSE 输出新增字段。
- Modify: `assistant-web/src/features/workbench/types.ts`
  - 扩展前端事件和工具状态类型。
- Modify: `assistant-web/src/api/assistant.ts`
  - SSE 解析时传递新增字段。
- Test: `assistant-web/src/api/assistant.test.ts`
  - 覆盖 SSE 工具状态解析。
- Modify: `assistant-web/src/features/workbench/useWorkbenchState.ts`
  - 根据真实工具事件更新右侧工具状态和任务计划。
- Test: `assistant-web/src/features/workbench/useWorkbenchState.test.ts`
  - 覆盖工具状态、失败原因、耗时展示状态。
- Modify: `assistant-web/src/features/workbench/components/CommonToolsPanel.tsx`
  - 将右侧“常用工具”展示为“工具状态”。
- Modify: `assistant-web/src/features/workbench/components/CommonToolsPanel.module.css`
  - 补充状态、耗时和失败原因样式。
- Modify: `assistant-web/src/features/workbench/components/RightRail.tsx`
  - 将 `toolStatuses` 传入工具状态面板，替代静态 `commonTools`。
- Modify: `assistant-web/src/features/workbench/AssistantWorkbenchPage.tsx`
  - 调整右侧 rail 传参。
- Test: `assistant-web/src/app/App.test.tsx`
  - 覆盖右侧工具状态文案。

## 任务 1：扩展后端流式事件模型

**Files:**
- Modify: `assistant-backend/src/main/java/com/example/assistant/domain/chat/ChatStreamEvent.java`
- Modify: `assistant-backend/src/main/java/com/example/assistant/domain/chat/TaskExecutionStreamEvent.java`
- Test: `assistant-backend/src/test/java/com/example/assistant/application/AssistantOrchestratorServiceTest.java`

- [ ] **Step 1: 写失败测试，证明任务事件字段需要透传**

在 `AssistantOrchestratorServiceTest` 增加断言，使用 stub 任务流返回带 `toolName` 的事件，并断言最终 `ChatStreamEvent` 保留字段：

```java
assertThat(events)
        .filteredOn(event -> "status".equals(event.kind()))
        .anySatisfy(event -> {
            assertThat(event.phase()).isEqualTo("tool");
            assertThat(event.status()).isEqualTo("running");
            assertThat(event.toolName()).isEqualTo("网页搜索");
            assertThat(event.durationMs()).isNull();
            assertThat(event.errorMessage()).isNull();
        });
```

- [ ] **Step 2: 运行测试确认失败**

Run:

```powershell
mvn.cmd test -Dtest=AssistantOrchestratorServiceTest
```

Working directory: `assistant-backend`

Expected: 编译失败或测试失败，提示 `toolName()`、`durationMs()`、`errorMessage()` 不存在。

- [ ] **Step 3: 扩展 `ChatStreamEvent`**

将 record 字段扩展为：

```java
public record ChatStreamEvent(
        String kind,
        String content,
        String phase,
        String status,
        String conversationId,
        String error,
        List<RagSource> sources,
        String toolName,
        Long durationMs,
        String errorMessage
) {
}
```

更新现有 factory 方法，旧事件新增字段全部传 `null`。新增 status 重载：

```java
public static ChatStreamEvent status(
        String content,
        String phase,
        String status,
        String toolName,
        Long durationMs,
        String errorMessage
) {
    return new ChatStreamEvent("status", content, phase, status, null, null, null, toolName, durationMs, errorMessage);
}
```

保留旧方法：

```java
public static ChatStreamEvent status(String content, String phase, String status) {
    return status(content, phase, status, null, null, null);
}
```

- [ ] **Step 4: 扩展 `TaskExecutionStreamEvent`**

将 record 字段扩展为：

```java
String toolName,
Long durationMs,
String errorMessage
```

保留旧 `status(...)` 工厂方法，并新增重载：

```java
public static TaskExecutionStreamEvent status(
        String stage,
        String name,
        String status,
        String message,
        Integer stepIndex,
        Integer totalSteps,
        String toolName,
        Long durationMs,
        String errorMessage
) {
    return new TaskExecutionStreamEvent(
            "status",
            stage,
            name,
            status,
            message,
            stepIndex,
            totalSteps,
            null,
            toolName,
            durationMs,
            errorMessage
    );
}
```

- [ ] **Step 5: 更新 `AssistantOrchestratorService` 转换逻辑**

将 status 转换改为：

```java
return Flux.just(ChatStreamEvent.status(
        event.message(),
        event.stage(),
        event.status(),
        event.toolName(),
        event.durationMs(),
        event.errorMessage()
));
```

- [ ] **Step 6: 运行后端定向测试**

Run:

```powershell
mvn.cmd test -Dtest=AssistantOrchestratorServiceTest
```

Working directory: `assistant-backend`

Expected: `AssistantOrchestratorServiceTest` 通过。

## 任务 2：后端任务执行流输出真实工具状态

**Files:**
- Modify: `assistant-backend/src/main/java/com/example/assistant/application/TaskExecutionApplicationService.java`
- Test: `assistant-backend/src/test/java/com/example/assistant/application/TaskExecutionApplicationServiceTest.java`
- Test: `assistant-backend/src/test/java/com/example/assistant/api/ChatControllerTest.java`

- [ ] **Step 1: 写工具成功状态测试**

在 `TaskExecutionApplicationServiceTest` 中增加测试，构造推荐 `TOOL` 的任务计划，断言流中包含：

```java
assertThat(events)
        .filteredOn(event -> "status".equals(event.kind()))
        .anySatisfy(event -> {
            assertThat(event.stage()).isEqualTo("tool");
            assertThat(event.toolName()).isEqualTo("工具调用");
            assertThat(event.status()).isEqualTo("running");
        })
        .anySatisfy(event -> {
            assertThat(event.stage()).isEqualTo("tool");
            assertThat(event.toolName()).isEqualTo("工具调用");
            assertThat(event.status()).isEqualTo("success");
            assertThat(event.durationMs()).isGreaterThanOrEqualTo(0L);
        });
```

- [ ] **Step 2: 写工具失败状态测试**

在同一测试类中让 `toolChatApplicationService.chat(...)` 抛出 `RuntimeException("搜索服务暂不可用")`，断言：

```java
assertThat(events)
        .filteredOn(event -> "status".equals(event.kind()))
        .anySatisfy(event -> {
            assertThat(event.stage()).isEqualTo("tool");
            assertThat(event.toolName()).isEqualTo("工具调用");
            assertThat(event.status()).isEqualTo("failed");
            assertThat(event.errorMessage()).isEqualTo("搜索服务暂不可用");
        });
```

- [ ] **Step 3: 运行测试确认失败**

Run:

```powershell
mvn.cmd test -Dtest=TaskExecutionApplicationServiceTest
```

Working directory: `assistant-backend`

Expected: 测试失败，因为当前事件没有 `toolName/durationMs/errorMessage`。

- [ ] **Step 4: 增加工具状态发射方法**

在 `TaskExecutionApplicationService` 增加私有方法：

```java
private void emitToolStatus(FluxSink<TaskExecutionStreamEvent> sink,
                            String toolName,
                            String status,
                            String message,
                            Long durationMs,
                            String errorMessage,
                            Integer stepIndex,
                            Integer totalSteps) {
    if (sink == null) {
        return;
    }
    sink.next(TaskExecutionStreamEvent.status(
            "tool",
            toolName,
            status,
            message,
            stepIndex,
            totalSteps,
            toolName,
            durationMs,
            errorMessage
    ));
}
```

- [ ] **Step 5: 包裹 TOOL 场景执行**

在执行每个 `ExecutionScene` 时，如果 `scene.sceneType()` 是 `TOOL`：

```java
long startedAt = System.currentTimeMillis();
emitToolStatus(sink, "工具调用", "running", "正在调用工具", null, null, index + 1, totalSteps);
try {
    String output = executeScene(scene.sceneType(), scene.stepDescription(), planResponse.conversationId());
    long durationMs = System.currentTimeMillis() - startedAt;
    emitToolStatus(sink, "工具调用", "success", "工具调用完成", durationMs, null, index + 1, totalSteps);
    // 保持原有 materials 和 stepResults 逻辑
} catch (RuntimeException exception) {
    long durationMs = System.currentTimeMillis() - startedAt;
    emitToolStatus(sink, "工具调用", "failed", "工具调用失败", durationMs, exception.getMessage(), index + 1, totalSteps);
    throw exception;
}
```

实现时避免重复执行 `executeScene`，可以抽出 `executeSceneWithStatus(...)` 返回 output。

- [ ] **Step 6: PDF 状态使用工具字段**

PDF 生成也作为工具状态展示。调用前后发送：

```java
emitToolStatus(sink, "PDF生成", "running", "正在生成 PDF", null, null, totalSteps, totalSteps);
emitToolStatus(sink, "PDF生成", "success", "PDF 生成完成", durationMs, null, totalSteps, totalSteps);
```

失败时发送 `failed` 并返回失败响应。

- [ ] **Step 7: 更新 ChatController SSE 测试**

在 `ChatControllerTest` 现有 task stream 测试里，将 mock 事件改为带工具字段的 `TaskExecutionStreamEvent.status(...)`，断言响应 JSON 包含：

```java
.expectBody(String.class)
.value(body -> {
    assertThat(body).contains("\"toolName\":\"网页搜索\"");
    assertThat(body).contains("\"durationMs\":120");
});
```

- [ ] **Step 8: 运行后端相关测试**

Run:

```powershell
mvn.cmd test -Dtest=TaskExecutionApplicationServiceTest,AssistantOrchestratorServiceTest,ChatControllerTest
```

Working directory: `assistant-backend`

Expected: 三个测试类通过。

## 任务 3：前端 SSE 解析新增字段

**Files:**
- Modify: `assistant-web/src/features/workbench/types.ts`
- Modify: `assistant-web/src/api/assistant.ts`
- Test: `assistant-web/src/api/assistant.test.ts`

- [ ] **Step 1: 写失败测试**

在 `assistant.test.ts` 增加 `streamDispatchChat` 导入，并写测试模拟 SSE：

```ts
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
    toolName: "网页搜索",
    durationMs: 120,
    errorMessage: null
  });
});
```

- [ ] **Step 2: 运行测试确认失败**

Run:

```powershell
npm.cmd test -- --run src/api/assistant.test.ts
```

Working directory: `assistant-web`

Expected: 断言失败，因为 `onStatus` 没有收到新增字段。

- [ ] **Step 3: 扩展前端类型**

在 `ChatStreamDelta` 增加：

```ts
toolName?: string | null;
durationMs?: number | null;
errorMessage?: string | null;
```

在 `ChatStreamHandlers.onStatus` 事件类型增加同名字段。

在 `ToolStatusItem` 增加：

```ts
durationMs?: number | null;
errorMessage?: string | null;
```

- [ ] **Step 4: 传递新增字段**

在 `assistant.ts` 的 status 分支改为：

```ts
handlers.onStatus({
  content: data.content,
  phase: data.phase ?? undefined,
  status: data.status ?? undefined,
  toolName: data.toolName ?? null,
  durationMs: data.durationMs ?? null,
  errorMessage: data.errorMessage ?? null
});
```

- [ ] **Step 5: 运行前端 API 测试**

Run:

```powershell
npm.cmd test -- --run src/api/assistant.test.ts
```

Working directory: `assistant-web`

Expected: `assistant api` 测试通过。

## 任务 4：前端状态管理消费真实工具状态

**Files:**
- Modify: `assistant-web/src/features/workbench/useWorkbenchState.ts`
- Test: `assistant-web/src/features/workbench/useWorkbenchState.test.ts`

- [ ] **Step 1: 写工具成功状态测试**

在 `useWorkbenchState.test.ts` 增加测试，让 `streamDispatchChat` 触发：

```ts
handlers.onStatus({
  content: "网页搜索工具调用完成",
  phase: "tool",
  status: "success",
  toolName: "网页搜索",
  durationMs: 120,
  errorMessage: null
});
```

断言：

```ts
expect(result.current.toolStatuses[0]).toMatchObject({
  name: "网页搜索",
  status: "success",
  durationMs: 120,
  errorMessage: null
});
expect(result.current.taskPlans[0]?.status).toBe("success");
```

- [ ] **Step 2: 写工具失败状态测试**

触发：

```ts
handlers.onStatus({
  content: "网页搜索工具调用失败",
  phase: "tool",
  status: "failed",
  toolName: "网页搜索",
  durationMs: 90,
  errorMessage: "搜索服务暂不可用"
});
```

断言：

```ts
expect(result.current.toolStatuses[0]).toMatchObject({
  name: "网页搜索",
  status: "failed",
  durationMs: 90,
  errorMessage: "搜索服务暂不可用"
});
expect(result.current.latestStatusMessage).toBe("网页搜索工具调用失败");
```

- [ ] **Step 3: 运行测试确认失败**

Run:

```powershell
npm.cmd test -- --run src/features/workbench/useWorkbenchState.test.ts
```

Working directory: `assistant-web`

Expected: 测试失败，因为 `toolStatuses` 当前只根据 `phase` 推导工具名。

- [ ] **Step 4: 扩展 `upsertToolStatus`**

将参数类型扩展为：

```ts
event: {
  content: string;
  phase?: string;
  status?: "running" | "success" | "failed";
  toolName?: string | null;
  durationMs?: number | null;
  errorMessage?: string | null;
}
```

生成 item 时优先使用 `toolName`：

```ts
const toolName = event.toolName?.trim() || phaseToToolName(event.phase);
const nextItem: ToolStatusItem = {
  name: toolName,
  description: event.errorMessage ?? event.content,
  status: event.status ?? "running",
  executor: event.phase?.toUpperCase() ?? "TASK",
  durationMs: event.durationMs ?? null,
  errorMessage: event.errorMessage ?? null
};
```

- [ ] **Step 5: 只在工具事件中更新具体工具**

在 `onStatus` 中继续调用 `upsertToolStatus`，但确保带 `toolName` 的事件不会被 `phaseToToolName("tool")` 覆盖为“工具调用”。

- [ ] **Step 6: 运行状态管理测试**

Run:

```powershell
npm.cmd test -- --run src/features/workbench/useWorkbenchState.test.ts
```

Working directory: `assistant-web`

Expected: `useWorkbenchState` 测试通过。

## 任务 5：右侧工具状态 UI 真实化

**Files:**
- Modify: `assistant-web/src/features/workbench/components/CommonToolsPanel.tsx`
- Modify: `assistant-web/src/features/workbench/components/CommonToolsPanel.module.css`
- Modify: `assistant-web/src/features/workbench/components/RightRail.tsx`
- Modify: `assistant-web/src/features/workbench/AssistantWorkbenchPage.tsx`
- Test: `assistant-web/src/app/App.test.tsx`

- [ ] **Step 1: 写失败测试**

在 `App.test.tsx` 增加断言：

```ts
expect(screen.getByText("工具状态")).toBeInTheDocument();
expect(screen.queryByText("常用工具")).not.toBeInTheDocument();
```

- [ ] **Step 2: 运行测试确认失败**

Run:

```powershell
npm.cmd test -- --run src/app/App.test.tsx
```

Working directory: `assistant-web`

Expected: 测试失败，因为当前标题仍是“常用工具”。

- [ ] **Step 3: 将面板改为接收 `ToolStatusItem[]`**

在 `CommonToolsPanel.tsx` 修改导入：

```ts
import type { ToolStatusItem } from "../types";
```

将 props 改为：

```ts
export function CommonToolsPanel({ items }: { items: ToolStatusItem[] }) {
```

标题改为：

```tsx
<h3>工具状态</h3>
```

卡片内容展示：

```tsx
<article key={`${item.name}-${item.executor}`} className={`${styles.card} ${styles[item.status]}`}>
  <div className={styles.icon}>{item.name.slice(0, 1)}</div>
  <strong>{item.name}</strong>
  <span className={styles.statusText}>{statusLabel[item.status]}</span>
  {item.durationMs != null ? <span className={styles.meta}>{item.durationMs}ms</span> : null}
  {item.errorMessage ? <p className={styles.error}>{item.errorMessage}</p> : null}
</article>
```

在组件内定义：

```ts
const statusLabel: Record<ToolStatusItem["status"], string> = {
  pending: "待开始",
  running: "进行中",
  success: "已完成",
  idle: "待调用",
  failed: "失败"
};
```

- [ ] **Step 4: 调整右侧 Rail 类型**

在 `RightRail.tsx` 中将 `commonTools` 类型改为 `ToolStatusItem[]`，传给 `CommonToolsPanel`。

在 `AssistantWorkbenchPage.tsx` 中将：

```tsx
commonTools={state.commonTools}
```

改为：

```tsx
commonTools={state.toolStatuses}
```

- [ ] **Step 5: 补 CSS 状态样式**

在 `CommonToolsPanel.module.css` 增加：

```css
.statusText,
.meta {
  font-size: 0.72rem;
  color: #64748b;
}

.running {
  border: 1px solid #7dd3fc;
}

.success {
  border: 1px solid #86efac;
}

.failed {
  border: 1px solid #fca5a5;
}

.error {
  margin: 0;
  font-size: 0.72rem;
  line-height: 1.35;
  color: #b42318;
  text-align: center;
}
```

- [ ] **Step 6: 运行前端定向测试**

Run:

```powershell
npm.cmd test -- --run src/app/App.test.tsx src/features/workbench/useWorkbenchState.test.ts
```

Working directory: `assistant-web`

Expected: 两个测试文件通过。

## 任务 6：全量验证

**Files:**
- No direct file edits.

- [ ] **Step 1: 运行后端测试**

Run:

```powershell
mvn.cmd test
```

Working directory: `assistant-backend`

Expected: 后端测试全部通过。

- [ ] **Step 2: 运行前端测试**

Run:

```powershell
npm.cmd test -- --run
```

Working directory: `assistant-web`

Expected: 前端测试全部通过。

- [ ] **Step 3: 运行前端构建**

Run:

```powershell
npm.cmd run build
```

Working directory: `assistant-web`

Expected: TypeScript 编译和 Vite 构建通过。若仍出现 chunk size warning，只记录为既有打包体积提示。

- [ ] **Step 4: 汇报结果**

最终汇报包含：

1. 后端事件新增字段。
2. 工具状态 UI 从静态“常用工具”变为真实“工具状态”。
3. 已运行的测试命令和结果。
4. 未执行 git commit，等待用户确认。

## 自检

- 设计文档中的后端事件扩展由任务 1、2 覆盖。
- 设计文档中的前端状态消费由任务 3、4 覆盖。
- 设计文档中的右侧工具状态展示由任务 5 覆盖。
- 设计文档中的普通聊天、RAG、上传不受影响由任务 6 全量测试覆盖。
- 本计划未包含任务持久化、刷新恢复、暂停、重试、取消，符合非目标。
