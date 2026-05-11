package com.example.assistant.application;

import com.example.assistant.domain.chat.ActionDecision;
import com.example.assistant.domain.chat.ActionType;
import com.example.assistant.domain.chat.ExecutionStepContext;
import com.example.assistant.domain.chat.Observation;
import com.example.assistant.domain.chat.StepOutcome;
import com.example.assistant.domain.chat.TaskExecutionStreamEvent;
import com.example.assistant.domain.rag.RagSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import reactor.core.publisher.FluxSink;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class StepLoopExecutor {

    private final StepDecider stepDecider;
    private final ActionExecutor actionExecutor;
    private final int maxRoundsPerStep;
    private final int maxTaskRounds;

    public StepLoopExecutor(StepDecider stepDecider,
                            ActionExecutor actionExecutor,
                            @Value("${assistant.react.max-rounds-per-step:3}") int maxRoundsPerStep,
                            @Value("${assistant.react.max-rounds:6}") int maxTaskRounds) {
        this.stepDecider = stepDecider;
        this.actionExecutor = actionExecutor;
        this.maxRoundsPerStep = Math.max(1, maxRoundsPerStep);
        this.maxTaskRounds = Math.max(1, maxTaskRounds);
    }

    public StepOutcome execute(int stepIndex,
                               String stepGoal,
                               String preferredAction,
                               String taskGoal,
                               String conversationId,
                               AtomicInteger totalRounds,
                               FluxSink<TaskExecutionStreamEvent> sink,
                               int totalSteps) {
        ExecutionStepContext context = ExecutionStepContext.initial(stepIndex, stepGoal, preferredAction, maxRoundsPerStep);

        while (!context.completed()
                && context.currentRound() <= maxRoundsPerStep
                && totalRounds.get() < maxTaskRounds) {
            ActionDecision decision = stepDecider.decide(context, taskGoal);
            if (decision.actionType() == ActionType.FINAL_STEP) {
                context = context.complete();
                break;
            }

            String actionName = resolveActionName(decision, stepGoal);
            emitStatus(sink, decision, stepGoal, "running", "正在执行 " + actionName, stepIndex, totalSteps, null, null, null);
            Observation observation = actionExecutor.execute(decision, conversationId);
            totalRounds.incrementAndGet();
            context = context.withDecision(decision).withObservation(observation).nextRound();
            emitStatus(
                    sink,
                    decision,
                    stepGoal,
                    observation.status().name().equals("FAILED") ? "failed" : "success",
                    buildObservationMessage(observation, actionName),
                    stepIndex,
                    totalSteps,
                    observation.status().name(),
                    observation.durationMs(),
                    observation.errorMessage()
            );
        }

        return summarize(context);
    }

    private String buildObservationMessage(Observation observation, String actionName) {
        if (observation.errorMessage() != null && !observation.errorMessage().isBlank()) {
            return actionName + " 失败：" + observation.errorMessage();
        }
        if (observation.status().name().equals("EMPTY")) {
            return actionName + " 未返回有效结果";
        }
        return actionName + " 已完成";
    }

    private StepOutcome summarize(ExecutionStepContext context) {
        List<Observation> observations = context.observations();
        List<RagSource> sources = new ArrayList<>();
        String summary = "";
        boolean success = false;
        for (Observation observation : observations) {
            sources.addAll(observation.sources());
            if (observation.status().name().equals("SUCCESS") && !observation.content().isBlank()) {
                summary = observation.content();
                success = true;
            }
        }
        if (!success && !observations.isEmpty()) {
            Observation last = observations.get(observations.size() - 1);
            summary = last.errorMessage() == null ? "" : last.errorMessage();
        }
        return new StepOutcome(success, summary, observations, List.copyOf(sources));
    }

    private void emitStatus(FluxSink<TaskExecutionStreamEvent> sink,
                            ActionDecision decision,
                            String stepGoal,
                            String status,
                            String message,
                            int stepIndex,
                            int totalSteps,
                            String observationStatus,
                            Long durationMs,
                            String errorMessage) {
        if (sink == null) {
            return;
        }
        sink.next(TaskExecutionStreamEvent.status(
                normalizeStage(decision.actionType()),
                stepGoal,
                status,
                message,
                stepIndex,
                totalSteps,
                decision.round(),
                decision.actionType().name(),
                observationStatus,
                resolveToolName(decision, stepGoal),
                durationMs,
                errorMessage
        ));
    }

    private String resolveActionName(ActionDecision decision, String stepGoal) {
        return switch (decision.actionType()) {
            case TOOL -> resolveToolName(decision, stepGoal);
            case RAG -> "知识检索";
            case GENERAL -> "通用分析";
            case FINAL_STEP -> "步骤完成";
        };
    }

    private String resolveToolName(ActionDecision decision, String stepGoal) {
        if (decision.actionType() != ActionType.TOOL) {
            return null;
        }
        String text = ((decision.input() == null ? "" : decision.input()) + " " + (stepGoal == null ? "" : stepGoal)).toLowerCase();
        if (containsAny(text, "搜索", "查", "官网", "网页", "景点", "门票", "开放时间", "交通", "天气", "新闻", "search", "websearch")) {
            return "网页搜索";
        }
        return "工具调用";
    }

    private boolean containsAny(String value, String... keywords) {
        for (String keyword : keywords) {
            if (value.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private String normalizeStage(ActionType actionType) {
        return switch (actionType) {
            case TOOL -> "tool";
            case RAG -> "knowledge";
            case GENERAL, FINAL_STEP -> "general";
        };
    }
}
