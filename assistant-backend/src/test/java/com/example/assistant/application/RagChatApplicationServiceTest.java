package com.example.assistant.application;

import com.example.assistant.advisor.MyLoggerAdvisor;
import com.example.assistant.domain.chat.ChatResponse;
import com.example.assistant.domain.chat.ChatStreamChunk;
import com.example.assistant.domain.chat.ChatStreamEvent;
import com.example.assistant.domain.rag.RagSearchResult;
import com.example.assistant.domain.rag.RagSource;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import reactor.core.publisher.Flux;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RagChatApplicationServiceTest {

    @Test
    void shouldReturnAnswerWithConversationId() {
        ChatClient chatClient = mock(ChatClient.class);
        ChatClient.ChatClientRequestSpec requestSpec = mock(ChatClient.ChatClientRequestSpec.class);
        ChatClient.CallResponseSpec callResponseSpec = mock(ChatClient.CallResponseSpec.class);
        RagService ragService = mock(RagService.class);
        MessageChatMemoryAdvisor memoryAdvisor = mock(MessageChatMemoryAdvisor.class);
        MyLoggerAdvisor loggerAdvisor = mock(MyLoggerAdvisor.class);
        RagSource source = new RagSource("doc-1", "assistant.md", 0, "RAG 是检索增强生成");

        when(ragService.search("什么是 RAG", 4)).thenReturn(new RagSearchResult(
                List.of("RAG 是检索增强生成"),
                List.of(source)
        ));
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.system(org.mockito.ArgumentMatchers.anyString())).thenReturn(requestSpec);
        when(requestSpec.user(org.mockito.ArgumentMatchers.contains("RAG 是检索增强生成"))).thenReturn(requestSpec);
        when(requestSpec.advisors(org.mockito.ArgumentMatchers.<java.util.function.Consumer<ChatClient.AdvisorSpec>>any())).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(callResponseSpec);
        when(callResponseSpec.content()).thenReturn("RAG 是检索增强生成");

        RagChatApplicationService service = new RagChatApplicationService(chatClient, ragService, memoryAdvisor, loggerAdvisor);

        ChatResponse response = service.chat("什么是 RAG", "rag-1");

        assertThat(response.conversationId()).isEqualTo("rag-1");
        assertThat(response.content()).contains("RAG");
        assertThat(response.sources()).containsExactly(source);
    }

    @Test
    void shouldReturnFallbackWhenNoKnowledgeRetrieved() {
        ChatClient chatClient = mock(ChatClient.class);
        RagService ragService = mock(RagService.class);
        MessageChatMemoryAdvisor memoryAdvisor = mock(MessageChatMemoryAdvisor.class);
        MyLoggerAdvisor loggerAdvisor = mock(MyLoggerAdvisor.class);

        when(ragService.search("链路规范是什么", 4)).thenReturn(new RagSearchResult(List.of(), List.of()));

        RagChatApplicationService service = new RagChatApplicationService(chatClient, ragService, memoryAdvisor, loggerAdvisor);

        ChatResponse response = service.chat("链路规范是什么", "rag-empty");

        assertThat(response.conversationId()).isEqualTo("rag-empty");
        assertThat(response.content()).isEqualTo("未检索到有效知识，请补充知识库内容后再试。");
        assertThat(response.sources()).isEmpty();
    }

    @Test
    void shouldStreamSourcesWithFileNameAfterAnswer() {
        ChatClient chatClient = mock(ChatClient.class);
        ChatClient.ChatClientRequestSpec requestSpec = mock(ChatClient.ChatClientRequestSpec.class);
        ChatClient.StreamResponseSpec streamResponseSpec = mock(ChatClient.StreamResponseSpec.class);
        RagService ragService = mock(RagService.class);
        MessageChatMemoryAdvisor memoryAdvisor = mock(MessageChatMemoryAdvisor.class);
        MyLoggerAdvisor loggerAdvisor = mock(MyLoggerAdvisor.class);
        RagSource source = new RagSource("doc-1", "assistant.md", 0, "RAG 是检索增强生成");

        when(ragService.search("什么是 RAG", 4)).thenReturn(new RagSearchResult(
                List.of("RAG 是检索增强生成"),
                List.of(source)
        ));
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.system(org.mockito.ArgumentMatchers.anyString())).thenReturn(requestSpec);
        when(requestSpec.user(org.mockito.ArgumentMatchers.contains("文件：assistant.md"))).thenReturn(requestSpec);
        when(requestSpec.advisors(org.mockito.ArgumentMatchers.<java.util.function.Consumer<ChatClient.AdvisorSpec>>any())).thenReturn(requestSpec);
        when(requestSpec.stream()).thenReturn(streamResponseSpec);
        when(streamResponseSpec.content()).thenReturn(Flux.just("RAG 是", "检索增强生成"));

        RagChatApplicationService service = new RagChatApplicationService(chatClient, ragService, memoryAdvisor, loggerAdvisor);

        ChatStreamChunk chunk = service.streamChat("什么是 RAG", "rag-stream", "");

        List<ChatStreamEvent> events = chunk.chunks().collectList().block();
        assertThat(events).extracting(ChatStreamEvent::kind).containsExactly("delta", "delta", "sources");
        assertThat(events.get(2).sources()).containsExactly(source);
    }
}
