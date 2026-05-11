import { startTransition, useMemo, useRef, useState } from "react";
import * as assistantApi from "../../api/assistant";
import type {
  ChatSessionSummary,
  ChatMessage,
  IndexedDocument,
  KnowledgeLibraryItem,
  KnowledgeSourceItem,
  OutputPreview,
  ProductToolItem,
  RecentFileItem,
  SecretaryItem,
  TaskFlowStep,
  TaskPlanListItem,
  ToolStatusItem,
  WorkbenchMode,
  RagSource,
  PersistedChatMessage
} from "./types";

type AssistantApi = typeof assistantApi;

const SECRETARIES: SecretaryItem[] = [
  { id: "general", name: "通用秘书", description: "处理通用任务与知识问答", badge: "通用", icon: "通" },
  { id: "meeting", name: "会议秘书", description: "安排会议与整理纪要", badge: "会议", icon: "会" },
  { id: "document", name: "文档秘书", description: "撰写和整理各类文档", badge: "文档", icon: "文" },
  { id: "analysis", name: "数据分析秘书", description: "分析数据并生成洞察", badge: "分析", icon: "数" },
  { id: "research", name: "市场调研秘书", description: "竞品分析与市场调研", badge: "调研", icon: "研" },
  { id: "project", name: "项目秘书", description: "推进任务和项目协作", badge: "项目", icon: "项" }
];

const DEFAULT_COMMON_TOOLS: ProductToolItem[] = [
  { id: "database", name: "数据库查询", icon: "db" },
  { id: "knowledge", name: "知识检索", icon: "book" },
  { id: "code", name: "代码执行", icon: "code" },
  { id: "chart", name: "图表生成", icon: "chart" },
  { id: "web", name: "网页抓取", icon: "web" },
  { id: "mail", name: "邮件发送", icon: "mail" }
];

const DEFAULT_RECENT_FILES: RecentFileItem[] = [
  { id: "weekly-doc", name: "销售复盘报告.docx", type: "doc", updatedAt: "2 分钟前" },
  { id: "competitor-sheet", name: "竞品分析对比表.xlsx", type: "sheet", updatedAt: "15 分钟前" },
  { id: "trend-pdf", name: "市场趋势分析报告.pdf", type: "pdf", updatedAt: "1 小时前" }
];

const DEFAULT_TASK_PLAN_ITEMS: TaskPlanListItem[] = [
  { id: "running-plan", name: "销售复盘报告生成中", status: "running", timeLabel: "进行中" },
  { id: "pending-research", name: "竞品调研分析", status: "pending", timeLabel: "待开始" },
  { id: "pending-product", name: "产品需求文档编写", status: "pending", timeLabel: "待开始" }
];

const DEFAULT_TOOLS: ToolStatusItem[] = [
  { name: "数据查询", description: "查询业务数据与结构化信息", status: "idle", executor: "MCP: Database" },
  { name: "数据分析", description: "执行分析与可视化计算", status: "idle", executor: "MCP: Python Executor" },
  { name: "文档检索", description: "检索模板、案例与知识材料", status: "idle", executor: "MCP: Knowledge" },
  { name: "网页搜索", description: "获取实时网页与资讯线索", status: "idle", executor: "MCP: Search" },
  { name: "结果整理", description: "整理结果并在需要时生成交付物", status: "idle", executor: "MCP: Assistant" }
];

const DEFAULT_KNOWLEDGE_SOURCES: KnowledgeSourceItem[] = [
  { title: "销售数据汇总.xlsx", type: "数据源", relevance: "98%" },
  { title: "销售复盘模板.docx", type: "文档", relevance: "92%" },
  { title: "行业分析报告.pdf", type: "文档", relevance: "85%" }
];

function createMessage(
  role: ChatMessage["role"],
  mode: WorkbenchMode,
  content: string,
  messageType: ChatMessage["messageType"] = "default"
): ChatMessage {
  return {
    id: crypto.randomUUID(),
    role,
    mode,
    content,
    createdAt: new Date().toISOString(),
    messageType
  };
}

function removeMessageById(messages: ChatMessage[], messageId: string) {
  return messages.filter((message) => message.id !== messageId);
}

function upsertAssistantMessage(
  messages: ChatMessage[],
  options: {
    assistantMessageId: string;
    pendingMessageId: string;
    mode: WorkbenchMode;
    content: string;
    replace?: boolean;
    sources?: RagSource[];
  }
) {
  const nextMessages = removeMessageById(messages, options.pendingMessageId);
  const existingIndex = nextMessages.findIndex(
    (message) => message.id === options.assistantMessageId
  );

  if (existingIndex === -1) {
    return [
      ...nextMessages,
      {
        id: options.assistantMessageId,
        role: "assistant" as const,
        mode: options.mode,
        content: options.content,
        createdAt: new Date().toISOString(),
        messageType: "default" as const,
        sources: options.sources
      }
    ];
  }

  return nextMessages.map((message, index) =>
    index === existingIndex
      ? {
          ...message,
          content: options.replace ? options.content : message.content + options.content,
          sources: options.sources ?? message.sources
        }
      : message
  );
}

function modeToSecretary(mode: WorkbenchMode): string {
  return {
    dispatch: "通用秘书",
    chat: "通用秘书",
    rag: "文档秘书",
    tool: "市场调研秘书"
  }[mode];
}

function buildOutputPreview(summary: string): OutputPreview | null {
  const trimmed = summary.trim();
  if (!trimmed) {
    return null;
  }

  const pdfMatch = trimmed.match(/PDF 输出：([^\n]+)/);
  return {
    title: pdfMatch ? "最新任务交付物" : "最新任务结果",
    pdfPath: pdfMatch?.[1]?.trim() ?? "",
    summary: trimmed,
    status: "ready"
  };
}

function buildSuccessMessage() {
  return "最近一次联调：主秘书已返回结果";
}

function createConversationId() {
  return `session-${crypto.randomUUID()}`;
}

function phaseToToolName(phase?: string) {
  switch (phase) {
    case "planning":
      return "任务规划";
    case "knowledge":
      return "信息检索";
    case "tool":
      return "工具调用";
    case "document":
      return "结果整理";
    case "pdf":
      return "生成交付";
    default:
      return "任务处理";
  }
}

function upsertToolStatus(
  current: ToolStatusItem[],
  event: {
    content: string;
    phase?: string;
    status?: "running" | "success" | "failed";
    toolName?: string | null;
    durationMs?: number | null;
    errorMessage?: string | null;
  }
) {
  const toolName = event.toolName?.trim() || phaseToToolName(event.phase);
  const nextItem: ToolStatusItem = {
    name: toolName,
    description: event.errorMessage ?? event.content,
    status: event.status ?? "running",
    executor: (event.phase ?? "assistant").toUpperCase(),
    durationMs: event.durationMs ?? null,
    errorMessage: event.errorMessage ?? null
  };

  const index = current.findIndex((item) => item.name === nextItem.name);
  if (index >= 0) {
    return [
      nextItem,
      ...current.filter((_, itemIndex) => itemIndex !== index)
    ].slice(0, 5);
  }

  return [nextItem, ...current].slice(0, 5);
}

function formatStatusContent(event: {
  content: string;
  phase?: string;
  status?: "running" | "success" | "failed";
  toolName?: string | null;
}) {
  const toolName = event.toolName?.trim();
  if (event.phase !== "tool" || !toolName) {
    return event.content;
  }

  if (event.content.includes("正在执行 TOOL")) {
    return `正在执行 ${toolName}`;
  }
  if (event.content.includes("TOOL 已完成")) {
    return `${toolName} 已完成`;
  }
  if (event.content.includes("TOOL 失败")) {
    return `${toolName} 失败`;
  }
  if (event.content.includes("工具调用失败")) {
    if (event.content.startsWith(toolName)) {
      return event.content.replace(`${toolName}工具调用`, toolName);
    }
    return event.content.replace("工具调用", toolName);
  }
  if (event.content.includes("工具调用完成")) {
    if (event.content.startsWith(toolName)) {
      return event.content.replace(`${toolName}工具调用`, toolName);
    }
    return event.content.replace("工具调用", toolName);
  }
  if (event.content.includes("工具调用中")) {
    if (event.content.startsWith(toolName)) {
      return event.content.replace(`${toolName}工具调用`, toolName);
    }
    return event.content.replace("工具调用", toolName);
  }
  return event.content;
}

function buildWarmupStatuses(): ToolStatusItem[] {
  return [
    {
      name: "任务规划",
      description: "主秘书正在分析需求并生成执行步骤",
      status: "running",
      executor: "PLANNING"
    }
  ];
}

function mapKnowledgeLibraries(selectedSecretary: string): KnowledgeLibraryItem[] {
  const bySecretary: Record<string, KnowledgeLibraryItem[]> = {
    "通用秘书": [
      { id: "product-docs", name: "产品文档库", countLabel: "1,245 个文档" },
      { id: "market-reports", name: "市场分析报告", countLabel: "892 个文档" },
      { id: "project-archive", name: "项目资料库", countLabel: "234 个文档" }
    ],
    "会议秘书": [
      { id: "meeting-template", name: "会议模板库", countLabel: "218 个文档" },
      { id: "minutes-history", name: "会议纪要归档", countLabel: "647 个文档" },
      { id: "calendar-rules", name: "会议规范资料", countLabel: "86 个文档" }
    ],
    "文档秘书": [
      { id: "product-docs", name: "产品文档库", countLabel: "1,245 个文档" },
      { id: "template-center", name: "模板中心", countLabel: "302 个模板" },
      { id: "policy-docs", name: "制度文档库", countLabel: "129 个文档" }
    ],
    "数据分析秘书": [
      { id: "bi-reports", name: "数据分析报告", countLabel: "415 份报告" },
      { id: "metric-center", name: "指标口径库", countLabel: "97 个指标" },
      { id: "dataset", name: "业务数据集", countLabel: "173 个数据集" }
    ],
    "市场调研秘书": [
      { id: "market-reports", name: "市场分析报告", countLabel: "892 个文档" },
      { id: "competitors", name: "竞品资料库", countLabel: "567 个文档" },
      { id: "public-news", name: "公开资讯库", countLabel: "2,413 条资讯" }
    ],
    "项目秘书": [
      { id: "project-archive", name: "项目资料库", countLabel: "234 个文档" },
      { id: "progress-board", name: "项目推进记录", countLabel: "76 个项目" },
      { id: "risk-library", name: "风险案例库", countLabel: "53 个案例" }
    ]
  };

  return bySecretary[selectedSecretary] ?? bySecretary["通用秘书"];
}

function mapRecentFiles(
  preview: OutputPreview | null,
  uploadedDocuments: IndexedDocument[]
): RecentFileItem[] {
  const uploadedFiles = uploadedDocuments.map((document) => ({
    id: document.documentId,
    name: document.fileName,
    type: document.fileType === "md" ? "md" as const : "txt" as const,
    updatedAt: "刚刚",
    canDelete: true
  }));

  if (!preview) {
    return [...uploadedFiles, ...DEFAULT_RECENT_FILES].slice(0, 4);
  }

  const fileType: RecentFileItem["type"] = preview.pdfPath ? "pdf" : "doc";

  return [
    {
      id: preview.title,
      name: preview.title,
      type: fileType,
      updatedAt: "刚刚"
    },
    ...uploadedFiles,
    ...DEFAULT_RECENT_FILES
  ].slice(0, 4);
}

function phaseToFlowIndex(phase?: string) {
  switch (phase) {
    case "planning":
    case "task":
    case "general":
      return 0;
    case "knowledge":
      return 1;
    case "tool":
      return 2;
    case "document":
      return 3;
    case "pdf":
      return 4;
    default:
      return -1;
  }
}

function mapTaskFlowSteps(
  activeScene: WorkbenchMode,
  toolStatuses: ToolStatusItem[],
  latestPhase: string | null,
  hasFinalAnswer: boolean
): TaskFlowStep[] {
  const activeIndex = phaseToFlowIndex(latestPhase ?? undefined);
  const successCount = hasFinalAnswer
    ? 5
    : toolStatuses.filter((item) => item.status === "success").length;

  return [
    "理解需求",
    "检索信息",
    "调用工具",
    "组织结果",
    "生成交付"
  ].map((label, index) => ({
    id: `step-${index}`,
    label,
    status:
      index < successCount
        ? "success"
        : index === activeIndex || (activeScene === "dispatch" && index === 0)
          ? "active"
          : "idle"
  }));
}

function mapTaskPlans(latestStatusMessage: string, hasFinalAnswer: boolean): TaskPlanListItem[] {
  if (!latestStatusMessage || latestStatusMessage === "等待发起第一次联调") {
    return DEFAULT_TASK_PLAN_ITEMS;
  }

  return [
    {
      id: "current-task",
      name: latestStatusMessage,
      status: hasFinalAnswer ? "success" : "running",
      timeLabel: hasFinalAnswer ? "已完成" : "进行中"
    },
    ...DEFAULT_TASK_PLAN_ITEMS.slice(1)
  ];
}

function mapRecommendedPrompts(selectedSecretary: string) {
  const bySecretary: Record<string, string[]> = {
    "通用秘书": [
      "帮我写一份产品需求文档",
      "分析一下这个竞品的优势",
      "生成一份周报总结",
      "制定下季度市场推广计划"
    ],
    "会议秘书": [
      "帮我整理今天的会议纪要",
      "生成一份会议行动项清单",
      "安排下周评审会议议程",
      "总结这次复盘会议重点"
    ],
    "文档秘书": [
      "帮我写一份产品需求文档",
      "整理一版对外汇报提纲",
      "润色这份方案说明",
      "生成一份项目周报"
    ],
    "数据分析秘书": [
      "帮我分析这个月的销售趋势",
      "整理一份数据异常说明",
      "生成季度数据复盘摘要",
      "输出一版指标洞察"
    ],
    "市场调研秘书": [
      "分析一下这个竞品的优势",
      "帮我搜集行业趋势资料",
      "整理一份市场调研摘要",
      "对比三家竞品策略"
    ],
    "项目秘书": [
      "制定下季度市场推广计划",
      "帮我拆解这个项目目标",
      "列一下本周推进事项",
      "整理项目风险和依赖"
    ]
  };

  return bySecretary[selectedSecretary] ?? bySecretary["通用秘书"];
}

function mapKnowledgeSourcesFromDocuments(documents: IndexedDocument[]): KnowledgeSourceItem[] {
  return documents.map((document) => ({
    title: document.fileName,
    type: "全局知识库",
    relevance: `${document.chunkCount} 个片段`
  }));
}

function parseMessageSources(metadataJson?: string | null): RagSource[] | undefined {
  if (!metadataJson) {
    return undefined;
  }
  try {
    const metadata = JSON.parse(metadataJson) as { sources?: RagSource[] };
    return metadata.sources;
  } catch {
    return undefined;
  }
}

function mapPersistedMessages(messages: PersistedChatMessage[]): ChatMessage[] {
  return messages.map((message) => ({
    id: String(message.id),
    role: message.role,
    mode: "dispatch",
    content: message.content,
    createdAt: message.createdAt,
    messageType: "default",
    sources: parseMessageSources(message.metadataJson)
  }));
}

export function useWorkbenchState(api: AssistantApi = assistantApi) {
  const [currentMode, setCurrentMode] = useState<WorkbenchMode>("dispatch");
  const [conversationId, setConversationId] = useState("");
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [activeScene, setActiveScene] = useState<WorkbenchMode>("dispatch");
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState("");
  const [connectionStatus, setConnectionStatus] = useState("后端待验证");
  const [latestStatusMessage, setLatestStatusMessage] = useState("等待发起第一次联调");
  const [latestPhase, setLatestPhase] = useState<string | null>(null);
  const [hasFinalAnswer, setHasFinalAnswer] = useState(false);
  const [selectedSecretary, setSelectedSecretary] = useState("通用秘书");
  const [toolStatuses, setToolStatuses] = useState<ToolStatusItem[]>(DEFAULT_TOOLS);
  const [knowledgeSources, setKnowledgeSources] = useState<KnowledgeSourceItem[]>(DEFAULT_KNOWLEDGE_SOURCES);
  const [uploadedDocuments, setUploadedDocuments] = useState<IndexedDocument[]>([]);
  const [chatSessions, setChatSessions] = useState<ChatSessionSummary[]>([]);
  const [outputPreview, setOutputPreview] = useState<OutputPreview | null>(null);
  const hasFailedStatusRef = useRef(false);
  const activeConversationIdRef = useRef("");
  const streamTokenRef = useRef(0);

  function setActiveConversationId(nextConversationId: string) {
    activeConversationIdRef.current = nextConversationId;
    setConversationId(nextConversationId);
  }

  function beginStream() {
    streamTokenRef.current += 1;
    return streamTokenRef.current;
  }

  function isCurrentStream(streamToken: number) {
    return streamTokenRef.current === streamToken;
  }

  function invalidateCurrentStream() {
    streamTokenRef.current += 1;
  }

  async function loadDocuments() {
    if (!api.listRagDocuments) {
      return;
    }

    try {
      const documents = await api.listRagDocuments();
      if (documents.length === 0) {
        return;
      }
      setUploadedDocuments(documents);
      setKnowledgeSources([
        ...mapKnowledgeSourcesFromDocuments(documents),
        ...DEFAULT_KNOWLEDGE_SOURCES
      ]);
    } catch (error) {
      const nextMessage = error instanceof Error ? error.message : "文档列表加载失败";
      setErrorMessage(nextMessage);
      setLatestStatusMessage(nextMessage);
    }
  }

  async function loadSessions() {
    if (!api.listChatSessions) {
      return;
    }

    try {
      const sessions = await api.listChatSessions();
      if (sessions.length === 0 && chatSessions.length === 0) {
        return;
      }
      setChatSessions(sessions);
    } catch (error) {
      const nextMessage = error instanceof Error ? error.message : "会话列表加载失败";
      setErrorMessage(nextMessage);
      setLatestStatusMessage(nextMessage);
    }
  }

  async function openSession(sessionId: string) {
    if (!api.listChatSessionMessages) {
      return;
    }

    try {
      const persistedMessages = await api.listChatSessionMessages(sessionId);
      invalidateCurrentStream();
      setActiveConversationId(sessionId);
      setMessages(mapPersistedMessages(persistedMessages));
      setActiveScene("dispatch");
      setCurrentMode("dispatch");
      setConnectionStatus("后端已连接");
      setLatestStatusMessage("已加载历史会话");
    } catch (error) {
      const nextMessage = error instanceof Error ? error.message : "会话消息加载失败";
      setErrorMessage(nextMessage);
      setLatestStatusMessage(nextMessage);
    }
  }

  async function deleteSession(sessionId: string) {
    if (!api.deleteChatSession) {
      return;
    }

    try {
      await api.deleteChatSession(sessionId);
      setChatSessions((current) => current.filter((session) => session.id !== sessionId));
      if (conversationId === sessionId) {
        clearConversation();
      }
    } catch (error) {
      const nextMessage = error instanceof Error ? error.message : "会话删除失败";
      setErrorMessage(nextMessage);
      setLatestStatusMessage(nextMessage);
    }
  }

  async function resolveChat(
    mode: WorkbenchMode,
    trimmed: string,
    pendingMessageId: string,
    requestConversationId: string,
    streamToken: number
  ) {
    const requestMap = {
      dispatch: api.streamDispatchChat,
      chat: api.streamChat,
      rag: api.streamRagChat,
      tool: api.streamToolChat
    } as const;

    const assistantMessageId = crypto.randomUUID();

    await requestMap[mode](
      { message: trimmed, conversationId: requestConversationId },
      {
        onPlan: (content) => {
          if (!isCurrentStream(streamToken)) {
            return;
          }
          setConnectionStatus("后端已连接");
          setSelectedSecretary("项目秘书");
          setActiveScene("dispatch");
          setLatestPhase("planning");
          setLatestStatusMessage("主秘书已生成任务规划");
          setToolStatuses(buildWarmupStatuses());
          setMessages((current) => [
            ...removeMessageById(current, pendingMessageId),
            createMessage("assistant", "dispatch", content, "plan")
          ]);
        },
        onStatus: (event) => {
          if (!isCurrentStream(streamToken)) {
            return;
          }
          const statusContent = formatStatusContent(event);
          setConnectionStatus("后端已连接");
          setLatestPhase(event.phase ?? null);
          setLatestStatusMessage(statusContent);
          if (event.status === "failed") {
            hasFailedStatusRef.current = true;
          }
          setToolStatuses((current) => upsertToolStatus(current, event));
          setMessages((current) => {
            const nextMessages = removeMessageById(current, pendingMessageId);
            const lastMessage = nextMessages.at(-1);
            if (
              lastMessage?.messageType === "status" &&
              lastMessage.content === statusContent
            ) {
              return nextMessages;
            }
            return [
              ...nextMessages,
              createMessage("system", "dispatch", statusContent, "status")
            ];
          });
        },
        onDocument: (content, nextConversationId) => {
          if (!isCurrentStream(streamToken)) {
            return;
          }
          setConnectionStatus("后端已连接");
          if (nextConversationId) {
            setActiveConversationId(nextConversationId);
          }
          setHasFinalAnswer(true);
          setOutputPreview(buildOutputPreview(content));
          setMessages((current) =>
            upsertAssistantMessage(current, {
              assistantMessageId,
              pendingMessageId,
              mode,
              content,
              replace: true
            })
          );
        },
        onDelta: (delta, nextConversationId) => {
          if (!isCurrentStream(streamToken)) {
            return;
          }
          setConnectionStatus("后端已连接");
          if (nextConversationId) {
            setActiveConversationId(nextConversationId);
          }
          setHasFinalAnswer(true);
          setOutputPreview((current) => buildOutputPreview(`${current?.summary ?? ""}${delta}`));
          setMessages((current) =>
            upsertAssistantMessage(current, {
              assistantMessageId,
              pendingMessageId,
              mode,
              content: delta
            })
          );
        },
        onSources: (sources) => {
          if (!isCurrentStream(streamToken)) {
            return;
          }
          setMessages((current) =>
            upsertAssistantMessage(current, {
              assistantMessageId,
              pendingMessageId,
              mode,
              content: "",
              sources
            })
          );
        },
        onDone: ({ conversationId: nextConversationId }) => {
          if (!isCurrentStream(streamToken)) {
            return;
          }
          setConnectionStatus("后端已连接");
          if (!hasFailedStatusRef.current) {
            setLatestStatusMessage(buildSuccessMessage());
          }
          if (nextConversationId) {
            setActiveConversationId(nextConversationId);
          }
          setMessages((current) => removeMessageById(current, pendingMessageId));
        },
        onError: (message) => {
          if (!isCurrentStream(streamToken)) {
            return;
          }
          throw new Error(message);
        }
      }
    );

  }

  async function submit(message: string, mode: WorkbenchMode) {
    const trimmed = message.trim();
    if (!trimmed) {
      return;
    }

    const pendingMessageId = crypto.randomUUID();
    const requestConversationId = activeConversationIdRef.current || createConversationId();
    const streamToken = beginStream();

    setIsSubmitting(true);
    setActiveConversationId(requestConversationId);
    setErrorMessage("");
    setHasFinalAnswer(false);
    setConnectionStatus("后端处理中");
    setLatestStatusMessage("主秘书正在处理中");
    setLatestPhase(null);
    hasFailedStatusRef.current = false;
    setToolStatuses(DEFAULT_TOOLS);
    setOutputPreview(null);
    setActiveScene(mode);
    setSelectedSecretary(modeToSecretary(mode));
    setMessages((current) => [
      ...current,
      createMessage("user", mode, trimmed),
      {
        id: pendingMessageId,
        role: "system",
        mode,
        content: "主秘书正在思考...",
        createdAt: new Date().toISOString(),
        messageType: "status"
      }
    ]);

    try {
      await resolveChat(mode, trimmed, pendingMessageId, requestConversationId, streamToken);
    } catch (error) {
      if (!isCurrentStream(streamToken)) {
        return;
      }
      const nextMessage = error instanceof Error ? error.message : "请求失败";

      startTransition(() => {
        setConnectionStatus("后端请求失败");
        setLatestStatusMessage("最近一次联调失败，请检查后端或模型配置");
        setErrorMessage(nextMessage);
        setMessages((current) => [
          ...removeMessageById(current, pendingMessageId),
          createMessage("system", mode, `请求失败：${nextMessage}`)
        ]);
      });
    } finally {
      if (isCurrentStream(streamToken)) {
        setIsSubmitting(false);
        void loadSessions();
      }
    }
  }

  function clearConversation() {
    invalidateCurrentStream();
    setActiveConversationId("");
    setMessages([]);
    setActiveScene("dispatch");
    setCurrentMode("dispatch");
    setErrorMessage("");
    setConnectionStatus("后端待验证");
    setLatestStatusMessage("等待发起第一次联调");
    setLatestPhase(null);
    hasFailedStatusRef.current = false;
    setHasFinalAnswer(false);
    setSelectedSecretary("通用秘书");
    setToolStatuses(DEFAULT_TOOLS);
    setOutputPreview(null);
  }

  async function uploadDocument(file: File) {
    try {
      setConnectionStatus("文档上传中");
      setLatestStatusMessage(`正在导入文档 ${file.name}`);
      const indexedDocument = await api.uploadRagDocument(file);
      setUploadedDocuments((current) => [indexedDocument, ...current]);
      setKnowledgeSources((current) => [
        {
          title: indexedDocument.fileName,
          type: "全局知识库",
          relevance: `${indexedDocument.chunkCount} 个片段`
        },
        ...current
      ]);
      setConnectionStatus("后端已连接");
      setLatestStatusMessage(`文档 ${indexedDocument.fileName} 已进入全局知识库`);
    } catch (error) {
      const nextMessage = error instanceof Error ? error.message : "文档上传失败";
      setConnectionStatus("文档上传失败");
      setLatestStatusMessage(nextMessage);
      setErrorMessage(nextMessage);
    }
  }

  async function deleteDocument(documentId: string) {
    const document = uploadedDocuments.find((item) => item.documentId === documentId);
    const documentName = document?.fileName ?? "文档";

    try {
      setConnectionStatus("文档删除中");
      setLatestStatusMessage(`正在删除文档 ${documentName}`);
      await api.deleteRagDocument(documentId);
      setUploadedDocuments((current) =>
        current.filter((item) => item.documentId !== documentId)
      );
      if (document) {
        setKnowledgeSources((current) =>
          current.filter((item) => item.title !== document.fileName)
        );
      }
      setConnectionStatus("后端已连接");
      setLatestStatusMessage(`文档 ${documentName} 已从全局知识库删除`);
    } catch (error) {
      const nextMessage = error instanceof Error ? error.message : "文档删除失败";
      setConnectionStatus("文档删除失败");
      setLatestStatusMessage(nextMessage);
      setErrorMessage(nextMessage);
    }
  }

  const secretaries = useMemo(() => SECRETARIES, []);
  const commonTools = useMemo(() => DEFAULT_COMMON_TOOLS, []);
  const knowledgeLibraries = useMemo(
    () => mapKnowledgeLibraries(selectedSecretary),
    [selectedSecretary]
  );
  const recentFiles = useMemo(
    () => mapRecentFiles(outputPreview, uploadedDocuments),
    [outputPreview, uploadedDocuments]
  );
  const taskFlowSteps = useMemo(
    () => mapTaskFlowSteps(activeScene, toolStatuses, latestPhase, hasFinalAnswer),
    [activeScene, hasFinalAnswer, latestPhase, toolStatuses]
  );
  const taskPlans = useMemo(
    () => mapTaskPlans(latestStatusMessage, hasFinalAnswer),
    [hasFinalAnswer, latestStatusMessage]
  );
  const recommendedPrompts = useMemo(
    () => mapRecommendedPrompts(selectedSecretary),
    [selectedSecretary]
  );

  return {
    currentMode,
    setCurrentMode,
    conversationId,
    messages,
    activeScene,
    isSubmitting,
    errorMessage,
    connectionStatus,
    latestStatusMessage,
    selectedSecretary,
    setSelectedSecretary,
    toolStatuses,
    knowledgeSources,
    chatSessions,
    outputPreview,
    secretaries,
    commonTools,
    knowledgeLibraries,
    recentFiles,
    taskFlowSteps,
    taskPlans,
    recommendedPrompts,
    loadDocuments,
    loadSessions,
    openSession,
    deleteSession,
    submit,
    uploadDocument,
    deleteDocument,
    clearConversation
  };
}
