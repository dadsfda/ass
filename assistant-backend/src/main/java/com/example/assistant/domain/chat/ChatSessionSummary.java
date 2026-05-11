package com.example.assistant.domain.chat;

import java.time.LocalDateTime;

public record ChatSessionSummary(
        String id,
        String title,
        String status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        LocalDateTime lastMessageAt
) {
}
