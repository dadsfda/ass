package com.example.assistant.application;

import com.example.assistant.domain.chat.ActionDecision;
import com.example.assistant.domain.chat.ActionType;
import com.example.assistant.domain.chat.Observation;
import com.example.assistant.domain.chat.ObservationStatus;
import com.example.assistant.domain.chat.StepOutcome;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StepLoopExecutorTest {

    @Test
    void shouldRunMultipleRoundsUntilStepFinalized() {
        StepDecider stepDecider = mock(StepDecider.class);
        ActionExecutor actionExecutor = mock(ActionExecutor.class);
        AtomicInteger totalRounds = new AtomicInteger();

        when(stepDecider.decide(any(), anyString()))
                .thenReturn(new ActionDecision(1, ActionType.RAG, "根据文档总结", "先查知识"))
                .thenReturn(new ActionDecision(2, ActionType.GENERAL, "整理后的结论", "已有知识，生成总结"))
                .thenReturn(new ActionDecision(3, ActionType.FINAL_STEP, "", "信息足够"));

        when(actionExecutor.execute(any(), anyString()))
                .thenReturn(new Observation(1, ActionType.RAG, ObservationStatus.SUCCESS, "知识片段", List.of(), null, 12))
                .thenReturn(new Observation(2, ActionType.GENERAL, ObservationStatus.SUCCESS, "整理后的结论", List.of(), null, 8));

        StepLoopExecutor stepLoopExecutor = new StepLoopExecutor(stepDecider, actionExecutor, 3, 6);

        StepOutcome outcome = stepLoopExecutor.execute(
                1,
                "补充相关知识",
                "RAG",
                "分析 agent 设计要求",
                "conv-1",
                totalRounds,
                null,
                4
        );

        assertThat(outcome.success()).isTrue();
        assertThat(outcome.observations()).hasSize(2);
        assertThat(outcome.summary()).contains("整理后的结论");
        assertThat(totalRounds.get()).isEqualTo(2);
    }
}
