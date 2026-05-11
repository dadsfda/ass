package com.example.assistant.domain.chat;

import com.example.assistant.domain.rag.RagSource;

import java.util.List;

public record StepOutcome(
        boolean success,
        String summary,
        List<Observation> observations,
        List<RagSource> sources
) {
}
