package com.example.assistant.application;

import com.example.assistant.domain.chat.ChatResponse;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import com.example.assistant.advisor.MyLoggerAdvisor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ChatApplicationServiceTest {

    @Test
    void shouldReturnChatResponseContent() {
        ChatClient chatClient = mock(ChatClient.class);
        ChatClient.ChatClientRequestSpec requestSpec = mock(ChatClient.ChatClientRequestSpec.class);
        ChatClient.CallResponseSpec callResponseSpec = mock(ChatClient.CallResponseSpec.class);
        MessageChatMemoryAdvisor memoryAdvisor = mock(MessageChatMemoryAdvisor.class);
        MyLoggerAdvisor loggerAdvisor = mock(MyLoggerAdvisor.class);

        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user("你好")).thenReturn(requestSpec);
        when(requestSpec.advisors(org.mockito.ArgumentMatchers.<java.util.function.Consumer<ChatClient.AdvisorSpec>>any())).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(callResponseSpec);
        when(callResponseSpec.content()).thenReturn("你好，我是助手");

        ChatApplicationService service = new ChatApplicationService(chatClient, memoryAdvisor, loggerAdvisor);

        ChatResponse response = service.chat("你好", "c1");

        assertThat(response.conversationId()).isEqualTo("c1");
        assertThat(response.content()).isEqualTo("你好，我是助手");
    }
}
