package com.example.assistant.application;

import com.example.assistant.advisor.MyLoggerAdvisor;
import com.example.assistant.domain.chat.ChatResponse;
import com.example.assistant.domain.chat.ChatStreamChunk;
import com.example.assistant.domain.chat.ChatStreamEvent;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

@Service
public class ChatApplicationService implements AssistantScene {

    private final ChatClient chatClient;
    private final MessageChatMemoryAdvisor messageChatMemoryAdvisor;
    private final MyLoggerAdvisor myLoggerAdvisor;

    public ChatApplicationService(ChatClient chatClient,
                                  MessageChatMemoryAdvisor messageChatMemoryAdvisor,
                                  MyLoggerAdvisor myLoggerAdvisor) {
        this.chatClient = chatClient;
        this.messageChatMemoryAdvisor = messageChatMemoryAdvisor;
        this.myLoggerAdvisor = myLoggerAdvisor;
    }

    @Override
    public ChatResponse chat(String message, String conversationId) {
        return chat(message, conversationId, "");
    }

    @Override
    public ChatResponse chat(String message, String conversationId, String systemPrompt) {
        String actualConversationId = resolveConversationId(conversationId);
        ChatClient.ChatClientRequestSpec requestSpec = buildRequestSpec(message, actualConversationId, systemPrompt);
        String content = requestSpec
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
        return AssistantSceneType.GENERAL;
    }

    private String resolveConversationId(String conversationId) {
        return conversationId == null || conversationId.isBlank() ? "default" : conversationId;
    }

    private ChatClient.ChatClientRequestSpec buildRequestSpec(
            String message,
            String actualConversationId,
            String systemPrompt
    ) {
        ChatClient.ChatClientRequestSpec requestSpec = chatClient.prompt();
        if (systemPrompt != null && !systemPrompt.isBlank()) {
            requestSpec = requestSpec.system(systemPrompt);
        }
        return requestSpec
                .user(message)
                .advisors(spec -> spec
                        .advisors(messageChatMemoryAdvisor, myLoggerAdvisor)
                        .param("chat_memory_conversation_id", actualConversationId));
    }
}
