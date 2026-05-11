package com.example.assistant.domain.chat;

public record ActionDecision(
        int round,
        ActionType actionType,
        String input,
        String reason
) {
}
