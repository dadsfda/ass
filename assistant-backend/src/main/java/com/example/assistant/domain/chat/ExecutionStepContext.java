package com.example.assistant.domain.chat;

import java.util.ArrayList;
import java.util.List;

public record ExecutionStepContext(
        int stepIndex,
        String stepGoal,
        String preferredAction,
        int currentRound,
        int maxRounds,
        List<ActionDecision> decisions,
        List<Observation> observations,
        boolean completed
) {

    public static ExecutionStepContext initial(int stepIndex, String stepGoal, String preferredAction, int maxRounds) {
        return new ExecutionStepContext(
                stepIndex,
                stepGoal,
                preferredAction,
                1,
                maxRounds,
                List.of(),
                List.of(),
                false
        );
    }

    public ExecutionStepContext withDecision(ActionDecision decision) {
        List<ActionDecision> nextDecisions = new ArrayList<>(decisions);
        nextDecisions.add(decision);
        return new ExecutionStepContext(stepIndex, stepGoal, preferredAction, currentRound, maxRounds, List.copyOf(nextDecisions), observations, completed);
    }

    public ExecutionStepContext withObservation(Observation observation) {
        List<Observation> nextObservations = new ArrayList<>(observations);
        nextObservations.add(observation);
        return new ExecutionStepContext(stepIndex, stepGoal, preferredAction, currentRound, maxRounds, decisions, List.copyOf(nextObservations), completed);
    }

    public ExecutionStepContext nextRound() {
        return new ExecutionStepContext(stepIndex, stepGoal, preferredAction, currentRound + 1, maxRounds, decisions, observations, completed);
    }

    public ExecutionStepContext complete() {
        return new ExecutionStepContext(stepIndex, stepGoal, preferredAction, currentRound, maxRounds, decisions, observations, true);
    }

    public Observation latestObservation() {
        if (observations.isEmpty()) {
            return null;
        }
        return observations.get(observations.size() - 1);
    }
}
