package com.example.assistant.application;

import com.example.assistant.advisor.MyLoggerAdvisor;
import com.example.assistant.infrastructure.memory.InMemoryChatMemoryRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AssistantDispatchDecisionServiceTest {

    @Test
    void shouldClassifyConversationAsSimpleChatOrComplexTask() {
        ChatClient chatClient = mock(ChatClient.class);
        ChatClient.ChatClientRequestSpec requestSpec = mock(ChatClient.ChatClientRequestSpec.class);
        ChatClient.CallResponseSpec callResponseSpec = mock(ChatClient.CallResponseSpec.class);
        MyLoggerAdvisor loggerAdvisor = mock(MyLoggerAdvisor.class);
        InMemoryChatMemoryRepository repository = new InMemoryChatMemoryRepository();
        repository.saveAll("dispatch", java.util.List.of(
                UserMessage.builder().text("列出湖北2024年支持中小企业数字化转型的3条核心政策").build(),
                AssistantMessage.builder().content("这里是上一轮政策整理结果").build()
        ));

        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.system(anyString())).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.advisors(org.mockito.ArgumentMatchers.<java.util.function.Consumer<ChatClient.AdvisorSpec>>any()))
                .thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(callResponseSpec);
        when(callResponseSpec.content()).thenReturn("""
                {
                  "interactionType": "complex_task",
                  "capabilityType": "GENERAL",
                  "reason": "需要分步整理资料并输出结构化结果。"
                }
                """);

        AssistantDispatchDecisionService service = new AssistantDispatchDecisionService(
                chatClient,
                new ObjectMapper(),
                loggerAdvisor,
                new ConversationContextService(repository)
        );

        AssistantDispatchDecision decision = service.decide("帮我整理一份市场调研报告", "dispatch");

        assertThat(decision.interactionType()).isEqualTo("complex_task");
        assertThat(decision.isComplexTask()).isTrue();
        assertThat(decision.reason()).contains("结构化结果");
        verify(requestSpec).user(org.mockito.ArgumentMatchers.contains("最近对话上下文"));
        verify(requestSpec).user(org.mockito.ArgumentMatchers.contains("这里是上一轮政策整理结果"));
    }

    @Test
    void shouldRemainCompatibleWithLegacyDecisionPayload() {
        ChatClient chatClient = mock(ChatClient.class);
        ChatClient.ChatClientRequestSpec requestSpec = mock(ChatClient.ChatClientRequestSpec.class);
        ChatClient.CallResponseSpec callResponseSpec = mock(ChatClient.CallResponseSpec.class);
        MyLoggerAdvisor loggerAdvisor = mock(MyLoggerAdvisor.class);

        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.system(anyString())).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.advisors(org.mockito.ArgumentMatchers.<java.util.function.Consumer<ChatClient.AdvisorSpec>>any()))
                .thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(callResponseSpec);
        when(callResponseSpec.content()).thenReturn("""
                {
                  "sceneType": "TOOL",
                  "complexTask": false,
                  "reason": "需要联网查询最新信息。"
                }
                """);

        AssistantDispatchDecisionService service = new AssistantDispatchDecisionService(
                chatClient,
                new ObjectMapper(),
                loggerAdvisor,
                new ConversationContextService(new InMemoryChatMemoryRepository())
        );

        AssistantDispatchDecision decision = service.decide("今天武汉天气怎么样", "legacy");

        assertThat(decision.interactionType()).isEqualTo("simple_chat");
        assertThat(decision.capabilityType()).isEqualTo(AssistantSceneType.TOOL);
        assertThat(decision.isComplexTask()).isFalse();
    }
}
