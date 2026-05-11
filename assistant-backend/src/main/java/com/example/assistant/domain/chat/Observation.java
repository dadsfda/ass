package com.example.assistant.domain.chat;

import com.example.assistant.domain.rag.RagSource;

import java.util.List;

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
