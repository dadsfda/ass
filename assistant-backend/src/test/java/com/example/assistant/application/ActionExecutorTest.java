package com.example.assistant.application;

import com.example.assistant.domain.chat.ActionDecision;
import com.example.assistant.domain.chat.ActionType;
import com.example.assistant.domain.chat.ChatResponse;
import com.example.assistant.domain.chat.Observation;
import com.example.assistant.domain.chat.ObservationStatus;
import com.example.assistant.domain.rag.RagSource;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ActionExecutorTest {

    @Test
    void shouldConvertRagChatResponseToSuccessObservation() {
        RagChatApplicationService ragChatApplicationService = mock(RagChatApplicationService.class);
        ToolChatApplicationService toolChatApplicationService = mock(ToolChatApplicationService.class);
        RagSource source = new RagSource("doc-1", "知识总结.md", 2, "片段");
        when(ragChatApplicationService.chat("根据文档总结", "conv-1"))
                .thenReturn(new ChatResponse("conv-1", "总结内容", List.of(source)));

        ActionExecutor actionExecutor = new ActionExecutor(ragChatApplicationService, toolChatApplicationService);

        Observation observation = actionExecutor.execute(
                new ActionDecision(1, ActionType.RAG, "根据文档总结", "首轮知识检索"),
                "conv-1"
        );

        assertThat(observation.status()).isEqualTo(ObservationStatus.SUCCESS);
        assertThat(observation.sources()).containsExactly(source);
        assertThat(observation.content()).isEqualTo("总结内容");
    }

    @Test
    void shouldTreatBlankToolResponseAsEmptyObservation() {
        RagChatApplicationService ragChatApplicationService = mock(RagChatApplicationService.class);
        ToolChatApplicationService toolChatApplicationService = mock(ToolChatApplicationService.class);
        when(toolChatApplicationService.chat("搜索景点信息", "conv-1"))
                .thenReturn(new ChatResponse("conv-1", "  "));

        ActionExecutor actionExecutor = new ActionExecutor(ragChatApplicationService, toolChatApplicationService);

        Observation observation = actionExecutor.execute(
                new ActionDecision(1, ActionType.TOOL, "搜索景点信息", "工具搜索"),
                "conv-1"
        );

        assertThat(observation.status()).isEqualTo(ObservationStatus.EMPTY);
    }
}
