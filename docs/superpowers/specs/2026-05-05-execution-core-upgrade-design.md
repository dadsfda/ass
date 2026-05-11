# 执行内核升级设计文档

## 1. 背景

当前系统已经具备以下能力：

- 主秘书分流简单对话与复杂任务
- 复杂任务先生成 `TaskPlanResponse`
- `TaskExecutionApplicationService` 按 `recommendedSceneOrder` 顺序执行 `RAG`、`TOOL`、`GENERAL`
- 后端通过 SSE 向前端推送 `plan`、`status`、`document`、`done` 等事件

当前问题也比较明确：

1. 任务执行仍偏静态工作流，缺少真正的“基于观察结果继续决策”的 Agent Loop。
2. `RAG`、`TOOL`、`GENERAL` 的执行结果没有统一抽象，空结果与失败无法清晰区分。
3. 复杂任务虽然已有 fallback，但整体仍是“顺序执行器”，不是“可恢复、可换动作的小循环”。
4. 复杂任务最终输出仍主要依赖步骤材料汇总，缺少 step 级结果与任务级综合的清晰边界。
5. SSE 事件能表达阶段状态，但还不能完整表达 step 内 round、action、observation 的执行轨迹。

本次升级目标是在不推翻现有前后端链路的前提下，把执行内核升级为：

```text
粗粒度任务规划 + 步内多轮 ReAct 小循环
```

## 2. 目标与非目标

### 2.1 目标

1. 保留现有任务规划入口，继续由 `TaskPlanningApplicationService` 生成粗粒度步骤。
2. 每个业务 step 进入自己的小循环，按 observation 动态决定下一步动作。
3. 统一动作执行结果结构，明确区分 `SUCCESS`、`EMPTY`、`FAILED`。
4. 支持 step 内多轮动作选择，而不是每个 step 只执行一次。
5. 保持现有 `RAG`、`TOOL`、`GENERAL` 能力服务不变，优先通过编排层升级达成效果。
6. 前端可继续消费现有 SSE 事件，同时补充 step round、action、observation 的必要信息。
7. 为后续接入 `REFLECT`、`ASK_USER`、`MEMORY_READ`、`CODE_CONTEXT` 预留扩展位。

### 2.2 非目标

本次不包含：

1. 多智能体协作
2. A2A 协议
3. 可视化工作流编排器
4. 独立反思 Agent
5. 长期记忆策略改造
6. 前端大范围交互重做

## 3. 方案总览

### 3.1 旧流程

```text
TaskPlanning
-> resolveBusinessScenes
-> for scene in scenes:
     executeScene(scene)
-> 汇总 materials
-> 生成最终 answer / document / pdf
```

### 3.2 新流程

```text
TaskPlanning
-> TaskExecutionApplicationService
-> for step in plannedSteps:
     StepLoopExecutor.execute(stepContext)
       -> StepDecider.decide(stepContext)
       -> ActionExecutor.execute(decision)
       -> Observation
       -> StepDecider.decide(...)
       -> ...
       -> StepOutcome
-> FinalSynthesizer.summarize(taskContext)
-> document / pdf
```

### 3.3 设计原则

1. **规划保留**：保留现有 `TaskPlanResponse`，避免推翻现有主秘书能力。
2. **循环下沉**：把动态性放到 step 内，而不是整个任务自由漂移。
3. **Observation 优先**：后续判断基于 observation，而不是仅基于 action 类型。
4. **规则优先，模型补充**：先用低成本规则判断 next action，必要时再让模型决策。
5. **SSE 兼容升级**：优先扩展现有事件结构，不破坏当前前端主链路。

## 4. 核心组件设计

### 4.1 `TaskExecutionApplicationService`

职责调整为任务级编排器：

1. 接收 `TaskPlanResponse`
2. 构造 `ExecutionTaskContext`
3. 遍历粗粒度业务步骤
4. 对每个 step 调用 `StepLoopExecutor`
5. 收集 `StepOutcome`
6. 调用 `FinalSynthesizer`
7. 视输出类型决定是否继续生成文档或 PDF

它不再直接承担：

1. 动作级决策
2. step 内 fallback 细节
3. observation 充分性判断

### 4.2 `StepLoopExecutor`

新增组件，负责单个 step 的多轮小循环。

职责：

1. 初始化 `ExecutionStepContext`
2. 循环调用 `StepDecider`
3. 执行动作并记录 `Observation`
4. 判断当前 step 是否完成
5. 达到 step 上限时强制收束
6. 输出 `StepOutcome`

建议默认上限：

- `assistant.react.max-rounds = 6`：整个任务总上限
- `assistant.react.max-rounds-per-step = 3`：单 step 默认上限

这样一个 3-step 任务理论上可能跑满 3+2+1，而不是每步都无限循环。

### 4.3 `StepDecider`

新增组件，负责 step 内“下一步做什么”。

第一版使用“规则优先 + LLM 补充”的混合策略：

#### 规则层

根据：

- 当前 step goal
- planning 给出的 preferred action
- 历史 observation
- 是否已出现失败 / 空结果

直接决定：

- 首轮优先动作
- 空结果时的换动作策略
- 成功但信息零散时是否转 `GENERAL`
- 连续失败时是否结束当前 step

#### 模型层

只有在规则无法明确决策时，才调用一个轻量 next-action prompt。

模型层输出限定为：

- `RAG`
- `TOOL`
- `GENERAL`
- `FINAL_STEP`

### 4.4 `ActionExecutor`

新增统一动作执行门面，内部仍复用现有应用服务。

建议拆为：

1. `RagActionExecutor`
2. `ToolActionExecutor`
3. `GeneralActionExecutor`

第一版为了控制改动，也可以只做一个 `ActionExecutor`，内部 `switch` 调现有服务；但接口要统一。

### 4.5 `FinalSynthesizer`

新增任务级综合器。

职责：

1. 汇总所有 `StepOutcome.summary`
2. 合并所有 `RagSource`
3. 统一生成最终 answer / report / document 内容
4. 保证复杂任务只输出一个主答案

这部分会替代当前“材料直接拼接 + 视情况再综合”的散落逻辑。

## 5. 核心数据结构

### 5.1 `ExecutionTaskContext`

```java
public record ExecutionTaskContext(
        String conversationId,
        String taskType,
        String goal,
        String finalOutputType,
        List<ExecutionStepContext> steps,
        List<StepOutcome> completedSteps,
        List<RagSource> collectedSources,
        boolean success
) {
}
```

### 5.2 `ExecutionStepContext`

```java
public record ExecutionStepContext(
        int stepIndex,
        String stepGoal,
        String preferredAction,
        int currentRound,
        int maxRounds,
        List<ActionDecision> decisions,
        List<Observation> observations,
        boolean completed
) {
}
```

### 5.3 `ActionDecision`

```java
public record ActionDecision(
        int round,
        ActionType actionType,
        String input,
        String reason
) {
}
```

### 5.4 `Observation`

```java
public record Observation(
        int round,
        ActionType actionType,
        ObservationStatus status,
        String content,
        List<RagSource> sources,
        String errorMessage,
        long durationMs
) {
}
```

### 5.5 `StepOutcome`

```java
public record StepOutcome(
        boolean success,
        String summary,
        List<Observation> observations,
        List<RagSource> sources
) {
}
```

### 5.6 枚举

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

## 6. Step 内执行流程

### 6.1 基本循环

```text
初始化 stepContext
while step 未完成 && round < stepMaxRounds && taskRounds < taskMaxRounds:
  1. StepDecider 决定 next action
  2. 如果是 FINAL_STEP，则结束 step
  3. ActionExecutor 执行动作
  4. 记录 Observation
  5. StepDecider 根据 observation 再判断：
     - 信息足够 -> 结束 step
     - 需要补充 -> 下一轮
     - 连续失败 -> 结束 step
```

### 6.2 默认策略

#### 首轮决策

1. 若 step goal 或整体 goal 明显包含“根据文档/知识库/上传资料”，首轮优先 `RAG`
2. 若包含“最新/官网/实时/开放时间/票价/交通方式/天气/新闻/价格”，首轮优先 `TOOL`
3. 若 step 是归纳、整理、总结、润色，首轮优先 `GENERAL`
4. 若 planning 明确给出 preferred action，则在不冲突时优先采用

#### 观察结果后的决策

1. `RAG -> EMPTY`
   - 若问题可能依赖公开资料，则转 `TOOL`
   - 否则转 `GENERAL` 说明资料不足并给出保守回答

2. `RAG -> FAILED`
   - 若是连接失败、TLS 失败等基础设施异常，优先转 `TOOL`
   - 若任务本身强依赖本地资料且无替代信息源，结束 step

3. `TOOL -> SUCCESS`
   - 若结果已结构化且充分，可直接 `FINAL_STEP`
   - 若结果零散，转 `GENERAL` 做归纳

4. `TOOL -> FAILED`
   - 可尝试转 `GENERAL` 基于已有材料回答
   - 若完全无材料，结束 step 并记录失败 observation

5. `GENERAL -> SUCCESS`
   - 一般结束当前 step
   - 若模型明确指出资料不足，可再补一次 `RAG` 或 `TOOL`

### 6.3 停止条件

当前 step 出现以下任一情况即停止：

1. `StepDecider` 返回 `FINAL_STEP`
2. 达到 `maxRoundsPerStep`
3. 整个任务达到 `maxRounds`
4. 已有 observation 足够形成 step summary
5. 当前 step 连续两次 `FAILED` 且无可替代动作

## 7. 最终答案与文档生成

### 7.1 Step 级产出

每个 step 结束后输出：

1. `summary`
2. `observations`
3. `sources`

### 7.2 Task 级综合

`FinalSynthesizer` 收集所有 `StepOutcome`：

1. 普通 `ANSWER`
   - 统一生成一个最终答案
   - 不直接拼接每个 step 的原始结果

2. `REPORT` / `DOCUMENT` / `MARKDOWN`
   - 将 step summary 作为材料输入文档生成器

3. `PDF`
   - 先生成最终文档，再交给 PDF 工具

## 8. SSE 事件升级

### 8.1 保持兼容的事件

继续保留：

- `plan`
- `status`
- `document`
- `delta`
- `done`
- `error`

### 8.2 `status` 扩展字段

建议在 `status` 事件里补充：

- `stepIndex`
- `totalSteps`
- `round`
- `actionType`
- `observationStatus`

示例：

```json
{
  "event": "status",
  "stage": "knowledge",
  "name": "补充相关知识和资料",
  "status": "running",
  "message": "第 2 步第 1 轮：正在执行 RAG",
  "stepIndex": 2,
  "totalSteps": 4,
  "round": 1,
  "actionType": "RAG",
  "observationStatus": null
}
```

动作完成后：

```json
{
  "event": "status",
  "stage": "knowledge",
  "name": "补充相关知识和资料",
  "status": "success",
  "message": "第 2 步第 1 轮：RAG 返回 2 条知识片段",
  "stepIndex": 2,
  "totalSteps": 4,
  "round": 1,
  "actionType": "RAG",
  "observationStatus": "SUCCESS"
}
```

前端第一版无需把这些字段全部显式展示，但要能消费和保留。

## 9. 与现有代码的落地映射

### 9.1 后端主要改动文件

1. `assistant-backend/src/main/java/com/example/assistant/application/TaskExecutionApplicationService.java`
   - 从顺排执行器改为任务级编排器

2. 新增
   - `assistant-backend/src/main/java/com/example/assistant/application/StepLoopExecutor.java`
   - `assistant-backend/src/main/java/com/example/assistant/application/StepDecider.java`
   - `assistant-backend/src/main/java/com/example/assistant/application/ActionExecutor.java`

3. 视实现复杂度新增
   - `assistant-backend/src/main/java/com/example/assistant/domain/chat/ExecutionStepContext.java`
   - `assistant-backend/src/main/java/com/example/assistant/domain/chat/ActionDecision.java`
   - `assistant-backend/src/main/java/com/example/assistant/domain/chat/Observation.java`
   - `assistant-backend/src/main/java/com/example/assistant/domain/chat/StepOutcome.java`

4. `assistant-backend/src/main/java/com/example/assistant/domain/chat/TaskExecutionStreamEvent.java`
   - 扩展 round / actionType / observationStatus 等字段

5. `assistant-backend/src/main/java/com/example/assistant/application/AssistantOrchestratorService.java`
   - 透传新的状态事件字段

6. `assistant-backend/src/main/java/com/example/assistant/interfaces/http/ChatController.java`
   - 保持 SSE 聚合兼容

### 9.2 前端主要改动文件

1. `assistant-web/src/types/chat.ts`
   - 扩展状态事件字段

2. `assistant-web/src/features/workbench/useWorkbenchState.ts`
   - 保持现有状态流，兼容 round / actionType

3. `assistant-web/src/features/workbench/components/MessageList.tsx`
   - 若需要，可补充更细的任务状态文案

本次前端不做大改，只做协议适配和必要展示。

## 10. 测试设计

### 10.1 后端单测重点

1. `RAG -> EMPTY -> TOOL -> GENERAL -> FINAL_STEP`
2. `RAG -> FAILED -> TOOL -> SUCCESS`
3. `TOOL -> SUCCESS -> GENERAL -> FINAL_STEP`
4. 达到 `maxRoundsPerStep` 后正确停止
5. 达到 `maxRounds` 后正确停止整个任务
6. 多个 step 的 `StepOutcome` 能正确综合为一个最终答案
7. SSE status 事件包含 round / actionType / observationStatus

### 10.2 前端单测重点

1. 新状态事件字段不会破坏现有消息流
2. 复杂任务状态可安全消费新增 round 信息
3. 旧事件结构仍可渲染

## 11. 配置项

建议新增：

```yaml
assistant:
  react:
    max-rounds: 6
    max-rounds-per-step: 3
    llm-decision-enabled: false
```

说明：

1. `max-rounds`
   - 整个任务总轮数上限

2. `max-rounds-per-step`
   - 单个 step 的最大轮数

3. `llm-decision-enabled`
   - 第一版默认关闭，先用规则决策
   - 后续规则不够时可按开关逐步引入模型判定

## 12. MVP 实施范围

本次 MVP 落地以下能力：

1. 新增 step 内多轮循环
2. 引入统一 `Observation`
3. 引入 `ActionDecision`
4. 引入 `StepOutcome`
5. `RAG`、`TOOL`、`GENERAL` 统一进入 `ActionExecutor`
6. 最终答案统一综合
7. SSE 状态事件扩展必要字段

本次明确不做：

1. `REFLECT`
2. `ASK_USER`
3. `MEMORY_READ`
4. `CODE_CONTEXT`
5. 前端新面板或复杂执行轨迹视图

## 13. 风险与应对

| 风险 | 影响 | 应对 |
| --- | --- | --- |
| step 内循环过多导致响应变慢 | 用户感知延迟增加 | 增加 `max-rounds-per-step` 上限，首版默认 3 |
| 规则决策不准确 | 动作切换不理想 | 首版先保守规则，后续再引入 `llm-decision-enabled` |
| SSE 字段扩展影响前端兼容 | 状态渲染异常 | 采用新增可选字段，不移除旧字段 |
| 任务级与 step 级汇总口径冲突 | 最终答案重复或偏题 | 引入 `FinalSynthesizer` 统一收口 |
| 单测覆盖不足 | 回归风险上升 | 以 step loop 和事件流为核心补测 |

## 14. 结论

本次设计不追求“一步到位的大而全 Agent”，而是将当前系统升级为：

```text
有规划、有观察、有动态换动作能力的受控执行内核
```

这个结构既能解决当前“看起来不像真正 Agent”的问题，也能和现有主秘书、RAG、工具、SSE 前端工作台平滑衔接，为后续继续补 `REFLECT`、记忆和更强路由能力打基础。
