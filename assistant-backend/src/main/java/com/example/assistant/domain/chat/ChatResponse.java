package com.example.assistant.domain.chat;

import com.example.assistant.domain.rag.RagSource;

import java.util.List;

public record ChatResponse(
        String conversationId,
        String content,
        List<RagSource> sources
) {
    public ChatResponse(String conversationId, String content) {
        this(conversationId, content, List.of());
    }
}
