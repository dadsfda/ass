package com.example.assistant.domain.chat;

import com.example.assistant.domain.rag.RagSource;

import java.util.List;

public record ChatStreamEvent(
        String kind,
        String content,
        String phase,
        String status,
        Integer round,
        String actionType,
        String observationStatus,
        String conversationId,
        String error,
        List<RagSource> sources,
        String toolName,
        Long durationMs,
        String errorMessage
) {
    public static ChatStreamEvent delta(String delta) {
        return new ChatStreamEvent("delta", delta, null, null, null, null, null, null, null, null, null, null, null);
    }

    public static ChatStreamEvent plan(String content) {
        return new ChatStreamEvent("plan", content, "planning", "success", null, null, null, null, null, null, null, null, null);
    }

    public static ChatStreamEvent status(String content, String phase, String status) {
        return status(content, phase, status, null, null, null, null, null, null);
    }

    public static ChatStreamEvent status(
            String content,
            String phase,
            String status,
            Integer round,
            String actionType,
            String observationStatus,
            String toolName,
            Long durationMs,
            String errorMessage
    ) {
        return new ChatStreamEvent(
                "status",
                content,
                phase,
                status,
                round,
                actionType,
                observationStatus,
                null,
                null,
                null,
                toolName,
                durationMs,
                errorMessage
        );
    }

    public static ChatStreamEvent document(String content) {
        return new ChatStreamEvent("document", content, "document", "success", null, null, null, null, null, null, null, null, null);
    }

    public static ChatStreamEvent sources(List<RagSource> sources) {
        return new ChatStreamEvent("sources", null, null, null, null, null, null, null, null, sources, null, null, null);
    }

    public static ChatStreamEvent done(String conversationId) {
        return new ChatStreamEvent("done", null, null, null, null, null, null, conversationId, null, null, null, null, null);
    }

    public static ChatStreamEvent error(String error) {
        return new ChatStreamEvent("error", null, null, null, null, null, null, null, error, null, null, null, null);
    }
}
