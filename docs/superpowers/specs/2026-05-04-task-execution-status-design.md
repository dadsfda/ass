# 复杂任务过程真实化设计

## 背景

当前系统已经具备主秘书分流、任务规划、任务执行、SSE 流式返回和前端状态展示能力。但前端右侧的任务计划、工具状态等区域仍有一部分来自静态或推导数据，用户很难判断复杂任务是否真的按步骤执行，也看不到工具调用的真实状态。

本设计聚焦下一阶段的演示可信度：让复杂任务执行过程实时展示“任务步骤 + 工具调用状态”。

## 目标

1. 用户发起复杂任务后，前端能看到任务规划、执行阶段、工具调用状态和最终完成状态。
2. 后端通过 SSE 输出结构化状态事件，前端直接消费这些事件更新 UI。
3. 工具调用需要展示运行中、成功、失败，并在成功或失败时可展示耗时或错误原因。
4. 保持当前架构轻量，不引入任务运行记录持久化。

## 非目标

1. 不做任务执行记录入库。
2. 不做刷新后的任务过程恢复。
3. 不做任务暂停、重试、取消。
4. 不展示每一步完整输入输出，只展示用户可理解的状态文案。
5. 不切换到 WebSocket，继续使用 SSE。

## 用户体验

复杂任务执行时，用户应看到：

1. 主秘书生成任务规划。
2. 顶部任务流程进入对应阶段。
3. 右侧任务计划显示当前步骤状态。
4. 右侧工具状态显示真实工具调用状态。
5. 工具失败时，状态区域展示失败原因，聊天消息中也给出可理解的失败说明。

右侧“常用工具”改名为“工具状态”，避免用户误以为这些卡片是可点击入口。

## 后端事件设计

沿用当前 `ChatStreamEvent` 事件类型：

- `plan`
- `status`
- `document`
- `delta`
- `sources`
- `done`
- `error`

本阶段主要增强 `status` 事件字段，而不是新增事件类型。

### status 事件字段

字段结构：

```json
{
  "kind": "status",
  "content": "正在调用网页搜索工具",
  "phase": "tool",
  "status": "running",
  "toolName": "网页搜索",
  "durationMs": null,
  "errorMessage": null
}
```

字段说明：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `kind` | string | 固定为 `status` |
| `content` | string | 展示给用户的状态文案 |
| `phase` | string | 当前阶段，如 `planning`、`rag`、`tool`、`document`、`final` |
| `status` | string | `running`、`success`、`failed` |
| `toolName` | string/null | 工具调用状态时填写，如 `网页搜索`、`网页抓取`、`PDF生成` |
| `durationMs` | number/null | 工具调用完成后的耗时 |
| `errorMessage` | string/null | 失败时的错误原因 |

### 阶段约定

第一版支持以下阶段：

| phase | 含义 |
| --- | --- |
| `planning` | 任务规划 |
| `rag` | 知识检索 |
| `tool` | 工具调用 |
| `document` | 文档生成 |
| `final` | 结果整理 |

### 工具状态约定

当执行器准备调用工具时，发送：

```json
{
  "kind": "status",
  "content": "正在调用网页搜索工具",
  "phase": "tool",
  "status": "running",
  "toolName": "网页搜索"
}
```

工具成功后，发送：

```json
{
  "kind": "status",
  "content": "网页搜索工具调用完成",
  "phase": "tool",
  "status": "success",
  "toolName": "网页搜索",
  "durationMs": 1280
}
```

工具失败后，发送：

```json
{
  "kind": "status",
  "content": "网页搜索工具调用失败",
  "phase": "tool",
  "status": "failed",
  "toolName": "网页搜索",
  "durationMs": 1280,
  "errorMessage": "搜索服务暂不可用"
}
```

## 后端服务边界

### `TaskExecutionApplicationService`

负责在复杂任务执行过程中输出结构化状态事件。

职责：

1. 在每个任务阶段开始、成功、失败时发出 `status`。
2. 在工具调用前后发出带 `toolName` 的 `status`。
3. 工具失败时返回 `failed` 状态和错误信息。
4. 不负责前端展示格式，只提供结构化字段。

### `AssistantOrchestratorService`

负责将任务执行事件转换为统一的 `ChatStreamEvent`。

职责：

1. 保留现有 `plan`、`document`、`delta` 转换逻辑。
2. 转换 `TaskExecutionStreamEvent.status` 时保留 `toolName`、`durationMs`、`errorMessage`。
3. 保证旧字段 `content`、`phase`、`status` 仍然存在，避免前端兼容问题。

### `ChatStreamEvent`

需要扩展字段：

1. `toolName`
2. `durationMs`
3. `errorMessage`

## 前端状态设计

### 类型扩展

前端 `ChatStreamEvent` 与 `StreamHandlers.onStatus` 增加：

1. `toolName?: string | null`
2. `durationMs?: number | null`
3. `errorMessage?: string | null`

### `useWorkbenchState`

当前已经有 `toolStatuses`、`taskPlans`、`taskFlowSteps` 等状态。下一步应从真实 `status` 事件驱动这些状态。

处理规则：

1. 收到 `plan`：任务计划区进入规划完成状态，工具状态进入等待执行状态。
2. 收到普通阶段 `status`：更新 `latestPhase`、`latestStatusMessage`、`taskPlans`。
3. 收到带 `toolName` 的 `status`：按 `toolName` 更新或插入 `toolStatuses`。
4. 收到 `document`：文档生成阶段成功，最终结果进入消息列表。
5. 收到 `error`：当前阶段和当前工具标记为失败。

### 右侧面板

调整内容：

1. `TaskPlanPanel` 展示真实任务步骤状态。
2. `CommonToolsPanel` 改名或展示文案改为“工具状态”。
3. 工具卡片不提供点击交互，只展示工具名、执行器、状态和失败原因。

## UI 状态映射

| 后端状态 | 前端展示 |
| --- | --- |
| `running` | 进行中 |
| `success` | 已完成 |
| `failed` | 失败 |

工具状态展示优先级：

1. 有 `toolName` 时显示工具名。
2. 有 `errorMessage` 时显示失败原因。
3. 有 `durationMs` 时显示耗时。
4. 没有工具事件时显示默认空状态或待调用状态。

## 测试策略

### 后端测试

1. `ChatStreamEvent` 能序列化新增字段。
2. 复杂任务流中包含工具 `running` 和 `success` 状态。
3. 工具失败时包含 `failed` 和 `errorMessage`。
4. `AssistantOrchestratorService` 转换事件时不丢失新增字段。

### 前端测试

1. `streamAssistant` 能解析 `toolName`、`durationMs`、`errorMessage`。
2. `useWorkbenchState` 收到工具状态后更新 `toolStatuses`。
3. 复杂任务状态事件能更新 `taskPlans` 和 `taskFlowSteps`。
4. 工具失败时右侧展示失败状态。

## 验收标准

1. 发起复杂任务后，前端能展示任务规划。
2. 复杂任务执行过程中，右侧任务计划根据后端事件变化。
3. 工具调用时，右侧工具状态显示具体工具名称和运行状态。
4. 工具成功时，状态变为已完成，并可展示耗时。
5. 工具失败时，状态变为失败，并展示错误原因。
6. 普通聊天、RAG 问答、文档上传不受影响。

## 迭代顺序

1. 扩展后端事件模型。
2. 后端任务执行流补充真实阶段事件和工具事件。
3. 前端 API 类型和 SSE 解析补充新字段。
4. 前端状态管理消费工具事件。
5. 右侧工具面板文案和状态展示调整。
6. 补测试并回归前端构建。

## 风险与应对

| 风险 | 影响 | 应对 |
| --- | --- | --- |
| 当前任务执行器没有真实工具耗时 | 工具状态不够可信 | 第一版用执行器包裹调用前后记录时间 |
| 模型规划步骤不稳定 | 任务计划显示不稳定 | 第一版任务步骤仍由执行器阶段事件驱动，不完全依赖模型文案 |
| 工具失败中断 SSE | 前端只看到请求失败 | 执行器捕获异常并先发送 `failed` 状态，再发送 `error` |
| 字段扩展破坏旧前端 | 流式解析异常 | 新字段保持可选，旧字段不改名 |
