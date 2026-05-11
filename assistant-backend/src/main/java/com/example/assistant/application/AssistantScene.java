package com.example.assistant.application;

import com.example.assistant.domain.chat.ChatResponse;
import com.example.assistant.domain.chat.ChatStreamChunk;
import com.example.assistant.domain.chat.ChatStreamEvent;
import reactor.core.publisher.Flux;

public interface AssistantScene {

    AssistantSceneType type();

    ChatResponse chat(String message, String conversationId);

    default ChatResponse chat(String message, String conversationId, String systemPrompt) {
        return chat(message, conversationId);
    }

    default ChatStreamChunk streamChat(String message, String conversationId) {
        ChatResponse response = chat(message, conversationId);
        return new ChatStreamChunk(response.conversationId(), Flux.just(ChatStreamEvent.delta(response.content())));
    }

    default ChatStreamChunk streamChat(String message, String conversationId, String systemPrompt) {
        return streamChat(message, conversationId);
    }
}
