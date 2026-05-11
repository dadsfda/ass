package com.example.assistant.application;

import com.example.assistant.domain.chat.ChatResponse;
import com.example.assistant.domain.chat.ChatStreamChunk;
import com.example.assistant.domain.chat.ChatStreamEvent;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

@Service
public class ToolChatApplicationService implements AssistantScene {

    private final ChatClient chatClient;
    private final ToolCallback[] toolCallbacks;
    private final ToolRoutingPolicy toolRoutingPolicy;

    public ToolChatApplicationService(ChatClient chatClient,
                                      ToolCallback[] toolCallbacks,
                                      ToolRoutingPolicy toolRoutingPolicy) {
        this.chatClient = chatClient;
        this.toolCallbacks = toolCallbacks;
        this.toolRoutingPolicy = toolRoutingPolicy;
    }

    @Override
    public ChatResponse chat(String message, String conversationId) {
        return chat(message, conversationId, "");
    }

    @Override
    public ChatResponse chat(String message, String conversationId, String systemPrompt) {
        String actualConversationId = resolveConversationId(conversationId);
        String content = buildRequestSpec(message, actualConversationId, systemPrompt)
                .call()
                .content();
        return new ChatResponse(actualConversationId, content);
    }

    @Override
    public ChatStreamChunk streamChat(String message, String conversationId, String systemPrompt) {
        String actualConversationId = resolveConversationId(conversationId);
        Flux<ChatStreamEvent> chunks = buildRequestSpec(message, actualConversationId, systemPrompt)
                .stream()
                .content()
                .map(ChatStreamEvent::delta);
        return new ChatStreamChunk(actualConversationId, chunks);
    }

    @Override
    public AssistantSceneType type() {
        return AssistantSceneType.TOOL;
    }

    private String resolveConversationId(String conversationId) {
        return conversationId == null || conversationId.isBlank() ? "default-tool" : conversationId;
    }

    private ChatClient.ChatClientRequestSpec buildRequestSpec(
            String message,
            String actualConversationId,
            String systemPrompt
    ) {
        ChatClient.ChatClientRequestSpec requestSpec = chatClient.prompt();
        String combinedPrompt = mergePrompts(systemPrompt, toolRoutingPolicy.buildSystemPrompt(message));
        if (!combinedPrompt.isBlank()) {
            requestSpec = requestSpec.system(combinedPrompt);
        }

        return requestSpec
                .user(message)
                .toolCallbacks(toolCallbacks);
    }

    private String mergePrompts(String primaryPrompt, String secondaryPrompt) {
        String safePrimaryPrompt = primaryPrompt == null ? "" : primaryPrompt.trim();
        String safeSecondaryPrompt = secondaryPrompt == null ? "" : secondaryPrompt.trim();
        if (safePrimaryPrompt.isBlank()) {
            return safeSecondaryPrompt;
        }
        if (safeSecondaryPrompt.isBlank()) {
            return safePrimaryPrompt;
        }
        return safePrimaryPrompt + "\n\n" + safeSecondaryPrompt;
    }
}
