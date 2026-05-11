package com.example.assistant.application;

import com.example.assistant.domain.chat.ChatResponse;
import com.example.assistant.infrastructure.prompt.PromptTemplateLoader;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.core.io.DefaultResourceLoader;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ToolChatApplicationServiceTest {

    @Test
    void shouldInjectSearchPromptForRealtimeQuestion() {
        ChatClient chatClient = mock(ChatClient.class);
        ChatClient.ChatClientRequestSpec requestSpec = mock(ChatClient.ChatClientRequestSpec.class);
        ChatClient.CallResponseSpec callResponseSpec = mock(ChatClient.CallResponseSpec.class);
        ToolCallback[] callbacks = new ToolCallback[0];
        ToolRoutingPolicy toolRoutingPolicy = new ToolRoutingPolicy(new PromptTemplateLoader(new DefaultResourceLoader()));

        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.system(anyString())).thenReturn(requestSpec);
        when(requestSpec.user("现在几点")).thenReturn(requestSpec);
        when(requestSpec.toolCallbacks(callbacks)).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(callResponseSpec);
        when(callResponseSpec.content()).thenReturn("当前时间是 10:00");

        ToolChatApplicationService service = new ToolChatApplicationService(chatClient, callbacks, toolRoutingPolicy);

        ChatResponse response = service.chat("现在几点", "tool-1");

        assertThat(response.conversationId()).isEqualTo("tool-1");
        assertThat(response.content()).contains("时间");
        verify(requestSpec).system(contains("优先调用搜索工具"));
    }

    @Test
    void shouldNotInjectSearchPromptForOfflineQuestion() {
        ChatClient chatClient = mock(ChatClient.class);
        ChatClient.ChatClientRequestSpec requestSpec = mock(ChatClient.ChatClientRequestSpec.class);
        ChatClient.CallResponseSpec callResponseSpec = mock(ChatClient.CallResponseSpec.class);
        ToolCallback[] callbacks = new ToolCallback[0];
        ToolRoutingPolicy toolRoutingPolicy = new ToolRoutingPolicy(new PromptTemplateLoader(new DefaultResourceLoader()));

        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user("把这段话总结一下")).thenReturn(requestSpec);
        when(requestSpec.toolCallbacks(callbacks)).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(callResponseSpec);
        when(callResponseSpec.content()).thenReturn("这是总结");

        ToolChatApplicationService service = new ToolChatApplicationService(chatClient, callbacks, toolRoutingPolicy);

        ChatResponse response = service.chat("把这段话总结一下", "tool-2");

        assertThat(response.conversationId()).isEqualTo("tool-2");
        assertThat(response.content()).isEqualTo("这是总结");
        verify(requestSpec, never()).system(anyString());
    }
}
