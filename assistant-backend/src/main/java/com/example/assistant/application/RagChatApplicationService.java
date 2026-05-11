package com.example.assistant.application;

import com.example.assistant.advisor.MyLoggerAdvisor;
import com.example.assistant.domain.chat.ChatResponse;
import com.example.assistant.domain.chat.ChatStreamChunk;
import com.example.assistant.domain.chat.ChatStreamEvent;
import com.example.assistant.domain.rag.RagSearchResult;
import com.example.assistant.domain.rag.RagSource;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

@Service
public class RagChatApplicationService implements AssistantScene {

    private static final int DEFAULT_TOP_K = 4;

    private final ChatClient chatClient;
    private final RagService ragService;
    private final MessageChatMemoryAdvisor messageChatMemoryAdvisor;
    private final MyLoggerAdvisor myLoggerAdvisor;

    public RagChatApplicationService(ChatClient chatClient,
                                     RagService ragService,
                                     MessageChatMemoryAdvisor messageChatMemoryAdvisor,
                                     MyLoggerAdvisor myLoggerAdvisor) {
        this.chatClient = chatClient;
        this.ragService = ragService;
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
        RagSearchResult searchResult = ragService.search(message, DEFAULT_TOP_K);
        if (searchResult.chunks().isEmpty()) {
            return new ChatResponse(actualConversationId, "未检索到有效知识，请补充知识库内容后再试。");
        }

        String content = buildRequestSpec(message, actualConversationId, systemPrompt, searchResult)
                .call()
                .content();

        if (content == null || content.isBlank()) {
            content = "未检索到有效知识，请补充知识库内容后再试。";
        }

        return new ChatResponse(actualConversationId, content, searchResult.sources());
    }

    @Override
    public ChatStreamChunk streamChat(String message, String conversationId, String systemPrompt) {
        String actualConversationId = resolveConversationId(conversationId);
        RagSearchResult searchResult = ragService.search(message, DEFAULT_TOP_K);
        if (searchResult.chunks().isEmpty()) {
            return new ChatStreamChunk(
                    actualConversationId,
                    Flux.just(ChatStreamEvent.delta("未检索到有效知识，请补充知识库内容后再试。"))
            );
        }

        Flux<ChatStreamEvent> chunks = buildRequestSpec(message, actualConversationId, systemPrompt, searchResult)
                .stream()
                .content()
                .map(ChatStreamEvent::delta)
                .concatWith(Flux.just(ChatStreamEvent.sources(searchResult.sources())));

        return new ChatStreamChunk(actualConversationId, chunks);
    }

    @Override
    public AssistantSceneType type() {
        return AssistantSceneType.RAG;
    }

    private String resolveConversationId(String conversationId) {
        return conversationId == null || conversationId.isBlank() ? "default-rag" : conversationId;
    }

    private ChatClient.ChatClientRequestSpec buildRequestSpec(
            String message,
            String actualConversationId,
            String systemPrompt,
            RagSearchResult searchResult
    ) {
        ChatClient.ChatClientRequestSpec requestSpec = chatClient.prompt();
        requestSpec = requestSpec.system(buildSystemPrompt(systemPrompt));

        return requestSpec
                .user(buildUserPrompt(message, searchResult))
                .advisors(spec -> spec
                        .advisors(messageChatMemoryAdvisor, myLoggerAdvisor)
                        .param("chat_memory_conversation_id", actualConversationId));
    }

    private String buildSystemPrompt(String systemPrompt) {
        String basePrompt = """
                你是知识问答秘书。
                请只依据提供的知识片段回答问题。
                如果知识片段不足以回答，请明确说明资料不足，不要编造。
                """;
        if (systemPrompt == null || systemPrompt.isBlank()) {
            return basePrompt;
        }
        return systemPrompt.trim() + "\n\n" + basePrompt;
    }

    private String buildUserPrompt(String message, RagSearchResult searchResult) {
        StringBuilder builder = new StringBuilder();
        builder.append("用户问题：").append(message).append("\n\n");
        builder.append("知识片段：\n");
        for (int index = 0; index < searchResult.chunks().size(); index++) {
            RagSource source = index < searchResult.sources().size() ? searchResult.sources().get(index) : null;
            builder.append("[来源").append(index + 1).append("]");
            if (source != null) {
                builder.append(" 文件：").append(source.fileName())
                        .append("，片段：").append(source.chunkIndex());
            }
            builder.append("\n内容：").append(searchResult.chunks().get(index)).append("\n\n");
        }
        builder.append("请基于以上知识片段回答用户问题。需要引用资料时，使用 [来源1] 这样的编号。");
        return builder.toString();
    }
}
