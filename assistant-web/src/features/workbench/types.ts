export type WorkbenchMode =
  | "dispatch"
  | "chat"
  | "rag"
  | "tool";

export interface ChatMessage {
  id: string;
  role: "user" | "assistant" | "system";
  mode: WorkbenchMode;
  content: string;
  createdAt: string;
  messageType?: "default" | "plan" | "status";
  sources?: RagSource[];
}

export interface ChatSessionSummary {
  id: string;
  title: string;
  status: string;
  createdAt: string;
  updatedAt: string;
  lastMessageAt: string;
}

export interface PersistedChatMessage {
  id: number;
  sessionId: string;
  role: "user" | "assistant" | "system";
  content: string;
  metadataJson?: string | null;
  createdAt: string;
}

export interface ChatPayload {
  message: string;
  conversationId?: string;
}

export interface ChatResult {
  conversationId: string;
  content: string;
  sources?: RagSource[];
}

export interface IndexedDocument {
  documentId: string;
  fileName: string;
  fileType: string;
  chunkCount: number;
  status: "indexed";
}

export interface RagSource {
  documentId: string;
  fileName: string;
  chunkIndex: number;
  snippet: string;
}

export interface ChatStreamPayload {
  message: string;
  conversationId?: string;
}

export interface ChatStreamDelta {
  kind?: "delta" | "plan" | "status" | "document" | "sources" | "done" | "error";
  content?: string | null;
  phase?: string | null;
  status?: "running" | "success" | "failed" | null;
  round?: number | null;
  actionType?: string | null;
  observationStatus?: string | null;
  conversationId?: string | null;
  error?: string | null;
  sources?: RagSource[] | null;
  toolName?: string | null;
  durationMs?: number | null;
  errorMessage?: string | null;
}

export interface ChatStreamDone {
  conversationId?: string | null;
}

export interface ChatStreamHandlers {
  onPlan: (content: string) => void;
  onStatus: (event: {
    content: string;
    phase?: string;
    status?: "running" | "success" | "failed";
    round?: number | null;
    actionType?: string | null;
    observationStatus?: string | null;
    toolName?: string | null;
    durationMs?: number | null;
    errorMessage?: string | null;
  }) => void;
  onDocument: (content: string, conversationId?: string) => void;
  onDelta: (delta: string, conversationId?: string) => void;
  onSources?: (sources: RagSource[]) => void;
  onDone: (payload: ChatStreamDone) => void;
  onError?: (message: string) => void;
}

export interface TaskExecutionStep {
  sceneType: string;
  stepDescription: string;
  status: string;
  output: string;
  errorMessage: string | null;
}

export interface TaskExecutionResult {
  conversationId: string;
  taskType: string;
  goal: string;
  success: boolean;
  steps: TaskExecutionStep[];
  finalDocument: string;
  pdfPath: string;
  summary: string;
}

export interface SecretaryItem {
  id?: string;
  name: string;
  description: string;
  badge?: string;
  icon?: string;
}

export interface ToolStatusItem {
  name: string;
  description: string;
  status: "pending" | "running" | "success" | "idle" | "failed";
  executor: string;
  durationMs?: number | null;
  errorMessage?: string | null;
}

export interface KnowledgeSourceItem {
  title: string;
  type: string;
  relevance: string;
}

export interface OutputPreview {
  title: string;
  pdfPath: string;
  summary: string;
  status: "idle" | "generating" | "ready";
}

export interface CapabilityItem {
  title: string;
  description: string;
  icon: string;
}

export interface NavItem {
  label: string;
  mode: WorkbenchMode;
  icon: string;
}

export interface QuickSceneItem {
  id: string;
  name: string;
}

export interface ProductToolItem {
  id: string;
  name: string;
  icon: string;
}

export interface KnowledgeLibraryItem {
  id: string;
  name: string;
  countLabel: string;
}

export interface RecentFileItem {
  id: string;
  name: string;
  type: "doc" | "sheet" | "pdf" | "md" | "txt";
  updatedAt: string;
  canDelete?: boolean;
}

export interface TaskFlowStep {
  id: string;
  label: string;
  status: "idle" | "active" | "success";
}

export interface TaskPlanListItem {
  id: string;
  name: string;
  status: "running" | "pending" | "success" | "failed";
  timeLabel: string;
}
