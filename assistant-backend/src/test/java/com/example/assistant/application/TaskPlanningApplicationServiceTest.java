package com.example.assistant.application;

import com.example.assistant.domain.chat.TaskPlanResponse;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TaskPlanningApplicationServiceTest {

    @Test
    void shouldBuildStructuredTaskPlanFromModelResponse() {
        ChatClient chatClient = mock(ChatClient.class);
        ChatClient.ChatClientRequestSpec requestSpec = mock(ChatClient.ChatClientRequestSpec.class);
        ChatClient.CallResponseSpec callResponseSpec = mock(ChatClient.CallResponseSpec.class);

        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.system(anyString())).thenReturn(requestSpec);
        when(requestSpec.user("帮我做一个行业研究计划")).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(callResponseSpec);
        when(callResponseSpec.content()).thenReturn("""
                {
                  "taskType": "行业研究",
                  "goal": "完成行业研究初稿",
                  "steps": [
                    "收集行业公开资料",
                    "整理关键公司与趋势",
                    "生成结构化研究报告"
                  ],
                  "recommendedSceneOrder": [
                    "TASK_PLANNING",
                    "TOOL",
                    "RAG",
                    "GENERAL"
                  ],
                  "finalOutputType": "REPORT"
                }
                """);

        TaskPlanningApplicationService service = new TaskPlanningApplicationService(chatClient);

        TaskPlanResponse response = service.plan("帮我做一个行业研究计划", "plan-1");

        assertThat(response.conversationId()).isEqualTo("plan-1");
        assertThat(response.taskType()).isEqualTo("行业研究");
        assertThat(response.steps()).containsExactly(
                "收集行业公开资料",
                "整理关键公司与趋势",
                "生成结构化研究报告");
        assertThat(response.recommendedSceneOrder()).containsExactly(
                "TASK_PLANNING",
                "TOOL",
                "RAG",
                "GENERAL");
        assertThat(response.finalOutputType()).isEqualTo("REPORT");
    }
}
