package com.example.assistant.domain.chat;

import reactor.core.publisher.Flux;

public record ChatStreamChunk(
        String conversationId,
        Flux<ChatStreamEvent> chunks
) {
}
