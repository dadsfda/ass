# 执行内核升级 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 将当前复杂任务执行器升级为“粗粒度计划 + 步内多轮 ReAct”的执行内核，并保持前后端主链路兼容。

**Architecture:** 保留现有 `TaskPlanResponse` 作为任务骨架，在后端新增 `StepLoopExecutor`、`StepDecider`、`ActionExecutor` 等组件，把 `RAG`、`TOOL`、`GENERAL` 的执行统一成 `Action -> Observation -> StepOutcome`，最后由任务级综合器统一收口。前端只做 SSE 协议兼容和轻量状态展示适配。

**Tech Stack:** Spring Boot、Spring AI、Reactor SSE、React、Vite、Vitest

---

### Task 1: 定义执行内核运行时模型

**Files:**
- Create: `assistant-backend/src/main/java/com/example/assistant/domain/chat/ActionType.java`
- Create: `assistant-backend/src/main/java/com/example/assistant/domain/chat/ObservationStatus.java`
- Create: `assistant-backend/src/main/java/com/example/assistant/domain/chat/ActionDecision.java`
- Create: `assistant-backend/src/main/java/com/example/assistant/domain/chat/Observation.java`
- Create: `assistant-backend/src/main/java/com/example/assistant/domain/chat/ExecutionStepContext.java`
- Create: `assistant-backend/src/main/java/com/example/assistant/domain/chat/StepOutcome.java`
- Test: `assistant-backend/src/test/java/com/example/assistant/domain/chat/ExecutionKernelModelTest.java`

- [ ] **Step 1: 写失败测试**

```java
@Test
void shouldCreateObservationWithSourcesAndStatus() {
    Observation observation = new Observation(
            1,
            ActionType.RAG,
            ObservationStatus.SUCCESS,
            "内容",
            List.of(new RagSource("doc-1", "需求文档.md", 1, "片段")),
            null,
            120L
    );

    assertThat(observation.actionType()).isEqualTo(ActionType.RAG);
    assertThat(observation.status()).isEqualTo(ObservationStatus.SUCCESS);
    assertThat(observation.sources()).hasSize(1);
}
```

- [ ] **Step 2: 运行测试确认失败**

Run: `mvn.cmd -Dtest=ExecutionKernelModelTest test`
Expected: FAIL，提示 `Observation` 或相关类型不存在

- [ ] **Step 3: 写最小实现**

```java
public enum ActionType {
    RAG,
    TOOL,
    GENERAL,
    FINAL_STEP
}
```

```java
public enum ObservationStatus {
    SUCCESS,
    EMPTY,
    FAILED
}
```

- [ ] **Step 4: 运行测试确认通过**

Run: `mvn.cmd -Dtest=ExecutionKernelModelTest test`
Expected: PASS

### Task 2: 让 StepDecider 能根据 observation 选择下一步动作

**Files:**
- Create: `assistant-backend/src/main/java/com/example/assistant/application/StepDecider.java`
- Test: `assistant-backend/src/test/java/com/example/assistant/application/StepDeciderTest.java`

- [ ] **Step 1: 写失败测试**

```java
@Test
void shouldFallbackToToolWhenRagObservationIsEmptyForRealtimeQuestion() {
    StepDecider decider = new StepDecider();
    ExecutionStepContext context = ExecutionStepContext.initial(
            1,
            "查询重庆景点开放时间和门票",
            "RAG",
            3
    ).withObservation(new Observation(
            1,
            ActionType.RAG,
            ObservationStatus.EMPTY,
            "",
            List.of(),
            null,
            10L
    ));

    ActionDecision decision = decider.decide(context, "查询重庆景点开放时间和门票");

    assertThat(decision.actionType()).isEqualTo(ActionType.TOOL);
}
```

- [ ] **Step 2: 运行测试确认失败**

Run: `mvn.cmd -Dtest=StepDeciderTest test`
Expected: FAIL，提示 `StepDecider` 或 `ExecutionStepContext.initial` 不存在

- [ ] **Step 3: 写最小实现**

```java
if (lastObservation.actionType() == ActionType.RAG
        && lastObservation.status() == ObservationStatus.EMPTY
        && needsRealtimeInformation(taskGoal, stepGoal)) {
    return new ActionDecision(nextRound, ActionType.TOOL, stepGoal, "RAG 无结果，改用工具搜索");
}
```

- [ ] **Step 4: 运行测试确认通过**

Run: `mvn.cmd -Dtest=StepDeciderTest test`
Expected: PASS

### Task 3: 统一 ActionExecutor 输出 Observation

**Files:**
- Create: `assistant-backend/src/main/java/com/example/assistant/application/ActionExecutor.java`
- Test: `assistant-backend/src/test/java/com/example/assistant/application/ActionExecutorTest.java`

- [ ] **Step 1: 写失败测试**

```java
@Test
void shouldConvertRagChatResponseToSuccessObservation() {
    when(ragChatApplicationService.chat("根据文档总结", "conv-1"))
            .thenReturn(new ChatResponse("conv-1", "总结内容", List.of(
                    new RagSource("doc-1", "知识总结.md", 2, "片段")
            )));

    Observation observation = actionExecutor.execute(
            new ActionDecision(1, ActionType.RAG, "根据文档总结", "首轮知识检索"),
            "conv-1"
    );

    assertThat(observation.status()).isEqualTo(ObservationStatus.SUCCESS);
    assertThat(observation.sources()).hasSize(1);
}
```

- [ ] **Step 2: 运行测试确认失败**

Run: `mvn.cmd -Dtest=ActionExecutorTest test`
Expected: FAIL

- [ ] **Step 3: 写最小实现**

```java
return switch (decision.actionType()) {
    case RAG -> toObservation(ragChatApplicationService.chat(decision.input(), conversationId), decision.round(), ActionType.RAG);
    case TOOL -> toObservation(toolChatApplicationService.chat(decision.input(), conversationId), decision.round(), ActionType.TOOL);
    case GENERAL -> new Observation(decision.round(), ActionType.GENERAL, ObservationStatus.SUCCESS, decision.input(), List.of(), null, durationMs);
    default -> throw new IllegalStateException("不支持的动作类型: " + decision.actionType());
};
```

- [ ] **Step 4: 运行测试确认通过**

Run: `mvn.cmd -Dtest=ActionExecutorTest test`
Expected: PASS

### Task 4: 引入 StepLoopExecutor

**Files:**
- Create: `assistant-backend/src/main/java/com/example/assistant/application/StepLoopExecutor.java`
- Test: `assistant-backend/src/test/java/com/example/assistant/application/StepLoopExecutorTest.java`

- [ ] **Step 1: 写失败测试**

```java
@Test
void shouldRunMultipleRoundsUntilStepFinalized() {
    when(stepDecider.decide(any(), anyString()))
            .thenReturn(new ActionDecision(1, ActionType.RAG, "根据文档总结", "先查知识"))
            .thenReturn(new ActionDecision(2, ActionType.GENERAL, "整理结论", "已有知识，生成总结"))
            .thenReturn(new ActionDecision(3, ActionType.FINAL_STEP, "", "信息足够"));

    when(actionExecutor.execute(any(), eq("conv-1")))
            .thenReturn(new Observation(1, ActionType.RAG, ObservationStatus.SUCCESS, "知识片段", List.of(), null, 12))
            .thenReturn(new Observation(2, ActionType.GENERAL, ObservationStatus.SUCCESS, "整理后的结论", List.of(), null, 8));

    StepOutcome outcome = stepLoopExecutor.execute(
            1,
            "补充相关知识",
            "RAG",
            "分析 agent 设计要求",
            "conv-1"
    );

    assertThat(outcome.success()).isTrue();
    assertThat(outcome.observations()).hasSize(2);
    assertThat(outcome.summary()).contains("整理后的结论");
}
```

- [ ] **Step 2: 运行测试确认失败**

Run: `mvn.cmd -Dtest=StepLoopExecutorTest test`
Expected: FAIL

- [ ] **Step 3: 写最小实现**

```java
while (context.currentRound() < maxRoundsPerStep && totalRoundsSupplier.getAsInt() < maxTaskRounds) {
    ActionDecision decision = stepDecider.decide(context, taskGoal);
    if (decision.actionType() == ActionType.FINAL_STEP) {
        return summarize(context);
    }
    Observation observation = actionExecutor.execute(decision, conversationId);
    context = context.withDecision(decision).withObservation(observation).nextRound();
}
return summarize(context);
```

- [ ] **Step 4: 运行测试确认通过**

Run: `mvn.cmd -Dtest=StepLoopExecutorTest test`
Expected: PASS

### Task 5: 重构 TaskExecutionApplicationService 为任务级编排器

**Files:**
- Modify: `assistant-backend/src/main/java/com/example/assistant/application/TaskExecutionApplicationService.java`
- Test: `assistant-backend/src/test/java/com/example/assistant/application/TaskExecutionApplicationServiceTest.java`

- [ ] **Step 1: 写失败测试**

```java
@Test
void shouldUseStepLoopOutcomesToBuildSingleAnswerSummary() {
    when(stepLoopExecutor.execute(eq(1), anyString(), anyString(), anyString(), anyString()))
            .thenReturn(new StepOutcome(true, "第一步结论", List.of(), List.of()));
    when(stepLoopExecutor.execute(eq(2), anyString(), anyString(), anyString(), anyString()))
            .thenReturn(new StepOutcome(true, "第二步结论", List.of(), List.of()));
    when(documentGenerationApplicationService.generate(anyString(), anyString(), anyList(), eq("ANSWER"), anyString()))
            .thenReturn("综合后的最终答案");

    TaskExecutionResponse response = taskExecutionApplicationService.execute(planResponse);

    assertThat(response.summary()).isEqualTo("综合后的最终答案");
}
```

- [ ] **Step 2: 运行测试确认失败**

Run: `mvn.cmd -Dtest=TaskExecutionApplicationServiceTest test`
Expected: FAIL

- [ ] **Step 3: 写最小实现**

```java
List<StepOutcome> outcomes = new ArrayList<>();
for (int index = 0; index < businessSteps.size() && totalRounds.get() < maxRounds; index++) {
    StepOutcome outcome = stepLoopExecutor.execute(...);
    outcomes.add(outcome);
}
```

- [ ] **Step 4: 运行测试确认通过**

Run: `mvn.cmd -Dtest=TaskExecutionApplicationServiceTest test`
Expected: PASS

### Task 6: 扩展 SSE 状态事件

**Files:**
- Modify: `assistant-backend/src/main/java/com/example/assistant/domain/chat/TaskExecutionStreamEvent.java`
- Modify: `assistant-backend/src/main/java/com/example/assistant/application/AssistantOrchestratorService.java`
- Modify: `assistant-backend/src/main/java/com/example/assistant/interfaces/http/ChatController.java`
- Test: `assistant-backend/src/test/java/com/example/assistant/application/AssistantOrchestratorServiceTest.java`

- [ ] **Step 1: 写失败测试**

```java
@Test
void streamChatShouldExposeRoundAndActionTypeInStatusEvent() {
    // 断言 status 事件 payload 中包含 round 和 actionType
}
```

- [ ] **Step 2: 运行测试确认失败**

Run: `mvn.cmd -Dtest=AssistantOrchestratorServiceTest test`
Expected: FAIL

- [ ] **Step 3: 写最小实现**

```java
public static TaskExecutionStreamEvent status(
        String stage,
        String name,
        String status,
        String message,
        Integer stepIndex,
        Integer totalSteps,
        Integer round,
        String actionType,
        String observationStatus
) {
    return new TaskExecutionStreamEvent("status", ...);
}
```

- [ ] **Step 4: 运行测试确认通过**

Run: `mvn.cmd -Dtest=AssistantOrchestratorServiceTest test`
Expected: PASS

### Task 7: 前端兼容新增状态字段

**Files:**
- Modify: `assistant-web/src/types/chat.ts`
- Modify: `assistant-web/src/features/workbench/useWorkbenchState.ts`
- Test: `assistant-web/src/features/workbench/useWorkbenchState.test.ts`

- [ ] **Step 1: 写失败测试**

```ts
it('preserves round and actionType from status event', () => {
  const event = {
    type: 'status',
    payload: {
      stage: 'knowledge',
      name: '补充相关知识',
      status: 'running',
      message: '第 1 轮执行 RAG',
      stepIndex: 1,
      totalSteps: 3,
      round: 1,
      actionType: 'RAG',
      observationStatus: null,
    },
  }

  // 断言状态被安全写入前端 store
})
```

- [ ] **Step 2: 运行测试确认失败**

Run: `npm.cmd test -- --run assistant-web/src/features/workbench/useWorkbenchState.test.ts`
Expected: FAIL

- [ ] **Step 3: 写最小实现**

```ts
export type ChatStatusPayload = {
  stage: string
  name: string
  status: string
  message: string
  stepIndex?: number | null
  totalSteps?: number | null
  round?: number | null
  actionType?: string | null
  observationStatus?: string | null
}
```

- [ ] **Step 4: 运行测试确认通过**

Run: `npm.cmd test -- --run assistant-web/src/features/workbench/useWorkbenchState.test.ts`
Expected: PASS

### Task 8: 全量验证

**Files:**
- Modify: `README.md`（如需补充新配置）

- [ ] **Step 1: 跑后端测试**

Run: `mvn.cmd test`
Expected: 所有后端测试通过

- [ ] **Step 2: 跑前端测试**

Run: `npm.cmd test -- --run`
Expected: 所有前端测试通过

- [ ] **Step 3: 跑前端构建**

Run: `npm.cmd run build`
Expected: 构建成功
