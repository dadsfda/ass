import { postJson, postSse } from "./client";
import type {
  ChatPayload,
  ChatResult,
  ChatSessionSummary,
  ChatStreamDelta,
  ChatStreamHandlers,
  ChatStreamPayload,
  IndexedDocument,
  PersistedChatMessage
} from "../features/workbench/types";

export function dispatchChat(payload: ChatPayload) {
  return postJson<ChatResult>("/api/chat/dispatch", payload);
}

export function sendChat(payload: ChatPayload) {
  return postJson<ChatResult>("/api/chat", payload);
}

export function sendRagChat(payload: ChatPayload) {
  return postJson<ChatResult>("/api/chat/rag", payload);
}

export function sendToolChat(payload: ChatPayload) {
  return postJson<ChatResult>("/api/chat/tool", payload);
}

export async function uploadRagDocument(file: File) {
  const body = new FormData();
  body.append("file", file);

  const response = await fetch("/api/rag/documents", {
    method: "POST",
    body
  });

  const raw = await response.text();
  const data = raw ? JSON.parse(raw) : {};

  if (!response.ok) {
    throw new Error(data.message ?? "文档上传失败");
  }

  return data as IndexedDocument;
}

export async function deleteRagDocument(documentId: string) {
  const response = await fetch(`/api/rag/documents/${encodeURIComponent(documentId)}`, {
    method: "DELETE"
  });

  const raw = await response.text();
  const data = raw ? JSON.parse(raw) : {};

  if (!response.ok) {
    throw new Error(data.message ?? "文档删除失败");
  }
}

export async function listRagDocuments() {
  const response = await fetch("/api/rag/documents", {
    method: "GET"
  });

  const raw = await response.text();
  const data = raw ? JSON.parse(raw) : [];

  if (!response.ok) {
    throw new Error(data.message ?? "文档列表加载失败");
  }

  return data as IndexedDocument[];
}

export async function listChatSessions() {
  const response = await fetch("/api/chat/sessions", {
    method: "GET"
  });

  const raw = await response.text();
  const data = raw ? JSON.parse(raw) : [];

  if (!response.ok) {
    throw new Error(data.message ?? "会话列表加载失败");
  }

  return data as ChatSessionSummary[];
}

export async function listChatSessionMessages(sessionId: string) {
  const response = await fetch(`/api/chat/sessions/${encodeURIComponent(sessionId)}/messages`, {
    method: "GET"
  });

  const raw = await response.text();
  const data = raw ? JSON.parse(raw) : [];

  if (!response.ok) {
    throw new Error(data.message ?? "会话消息加载失败");
  }

  return data as PersistedChatMessage[];
}

export async function deleteChatSession(sessionId: string) {
  const response = await fetch(`/api/chat/sessions/${encodeURIComponent(sessionId)}`, {
    method: "DELETE"
  });

  const raw = await response.text();
  const data = raw ? JSON.parse(raw) : {};

  if (!response.ok) {
    throw new Error(data.message ?? "会话删除失败");
  }
}

export function streamDispatchChat(
  payload: ChatStreamPayload,
  handlers: ChatStreamHandlers
) {
  return streamChatByPath("/api/chat/dispatch/stream", payload, handlers);
}

export function streamChat(payload: ChatStreamPayload, handlers: ChatStreamHandlers) {
  return streamChatByPath("/api/chat/stream", payload, handlers);
}

export function streamRagChat(
  payload: ChatStreamPayload,
  handlers: ChatStreamHandlers
) {
  return streamChatByPath("/api/chat/rag/stream", payload, handlers);
}

export function streamToolChat(
  payload: ChatStreamPayload,
  handlers: ChatStreamHandlers
) {
  return streamChatByPath("/api/chat/tool/stream", payload, handlers);
}

async function streamChatByPath(
  path: string,
  payload: ChatStreamPayload,
  handlers: ChatStreamHandlers
) {
  await postSse<ChatStreamDelta>(path, payload, ({ event, data }) => {
    if (event === "plan" && data.content) {
      handlers.onPlan(data.content);
      return;
    }

    if (event === "status" && data.content) {
      handlers.onStatus({
        content: data.content,
        phase: data.phase ?? undefined,
        status: data.status ?? undefined,
        round: data.round ?? null,
        actionType: data.actionType ?? null,
        observationStatus: data.observationStatus ?? null,
        toolName: data.toolName ?? null,
        durationMs: data.durationMs ?? null,
        errorMessage: data.errorMessage ?? null
      });
      return;
    }

    if (event === "document" && data.content) {
      handlers.onDocument(data.content, data.conversationId ?? undefined);
      return;
    }

    if (event === "delta" && data.content) {
      handlers.onDelta(data.content, data.conversationId ?? undefined);
      return;
    }

    if (event === "sources" && data.sources) {
      handlers.onSources?.(data.sources);
      return;
    }

    if (event === "done") {
      handlers.onDone({ conversationId: data.conversationId ?? undefined });
      return;
    }

    if (event === "error" && data.error) {
      handlers.onError?.(data.error);
    }
  });
}
