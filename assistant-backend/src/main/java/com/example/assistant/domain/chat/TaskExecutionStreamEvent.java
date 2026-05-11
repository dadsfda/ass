package com.example.assistant.domain.chat;

public record TaskExecutionStreamEvent(
        String kind,
        String stage,
        String name,
        String status,
        String message,
        Integer stepIndex,
        Integer totalSteps,
        Integer round,
        String actionType,
        String observationStatus,
        TaskExecutionResponse result,
        String toolName,
        Long durationMs,
        String errorMessage
) {
    public static TaskExecutionStreamEvent status(
            String stage,
            String name,
            String status,
            String message,
            Integer stepIndex,
            Integer totalSteps
    ) {
        return status(stage, name, status, message, stepIndex, totalSteps, null, null, null, null, null, null);
    }

    public static TaskExecutionStreamEvent status(
            String stage,
            String name,
            String status,
            String message,
            Integer stepIndex,
            Integer totalSteps,
            String toolName,
            Long durationMs,
            String errorMessage
    ) {
        return status(stage, name, status, message, stepIndex, totalSteps, null, null, null, toolName, durationMs, errorMessage);
    }

    public static TaskExecutionStreamEvent status(
            String stage,
            String name,
            String status,
            String message,
            Integer stepIndex,
            Integer totalSteps,
            Integer round,
            String actionType,
            String observationStatus,
            String toolName,
            Long durationMs,
            String errorMessage
    ) {
        return new TaskExecutionStreamEvent(
                "status",
                stage,
                name,
                status,
                message,
                stepIndex,
                totalSteps,
                round,
                actionType,
                observationStatus,
                null,
                toolName,
                durationMs,
                errorMessage
        );
    }

    public static TaskExecutionStreamEvent done(TaskExecutionResponse result) {
        return new TaskExecutionStreamEvent(
                "done",
                "done",
                "任务执行",
                result.success() ? "success" : "failed",
                result.summary(),
                null,
                null,
                null,
                null,
                null,
                result,
                null,
                null,
                null
        );
    }
}
