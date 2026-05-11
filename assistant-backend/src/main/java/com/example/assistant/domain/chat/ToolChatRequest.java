package com.example.assistant.domain.chat;

import jakarta.validation.constraints.NotBlank;

public record ToolChatRequest(
        @NotBlank(message = "message 不能为空") String message,
        String conversationId
) {
}
