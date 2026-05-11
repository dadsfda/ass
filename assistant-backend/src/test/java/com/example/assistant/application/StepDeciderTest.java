package com.example.assistant.application;

import com.example.assistant.domain.chat.ActionDecision;
import com.example.assistant.domain.chat.ActionType;
import com.example.assistant.domain.chat.ExecutionStepContext;
import com.example.assistant.domain.chat.Observation;
import com.example.assistant.domain.chat.ObservationStatus;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class StepDeciderTest {

    @Test
    void shouldFallbackToToolWhenRagObservationIsEmptyForRealtimeQuestion() {
        StepDecider decider = new StepDecider();
        ExecutionStepContext context = ExecutionStepContext.initial(
                1,
                "查询重庆景点开放时间和门票",
                "RAG",
                3
        ).withObservation(new Observation(
                1,
                ActionType.RAG,
                ObservationStatus.EMPTY,
                "",
                List.of(),
                null,
                10L
        ));

        ActionDecision decision = decider.decide(context, "查询重庆景点开放时间和门票");

        assertThat(decision.actionType()).isEqualTo(ActionType.TOOL);
        assertThat(decision.reason()).contains("RAG");
    }

    @Test
    void shouldFinishStepWhenGeneralObservationAlreadySucceeded() {
        StepDecider decider = new StepDecider();
        ExecutionStepContext context = ExecutionStepContext.initial(
                1,
                "整理最终结论",
                "GENERAL",
                3
        ).withObservation(new Observation(
                1,
                ActionType.GENERAL,
                ObservationStatus.SUCCESS,
                "这是最后结论",
                List.of(),
                null,
                5L
        ));

        ActionDecision decision = decider.decide(context, "整理最终结论");

        assertThat(decision.actionType()).isEqualTo(ActionType.FINAL_STEP);
    }
}
