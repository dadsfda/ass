package com.example.assistant.domain.chat;

import java.time.LocalDateTime;

public record PersistedChatMessage(
        Long id,
        String sessionId,
        String role,
        String content,
        String metadataJson,
        LocalDateTime createdAt
) {
}
