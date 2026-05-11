package com.example.assistant.domain.chat;

public record TaskExecutionStepResult(
        String sceneType,
        String description,
        String status,
        String output,
        String errorMessage
) {
}
