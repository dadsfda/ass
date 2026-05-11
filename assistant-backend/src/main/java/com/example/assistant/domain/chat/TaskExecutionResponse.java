package com.example.assistant.domain.chat;

import com.example.assistant.domain.rag.RagSource;

import java.util.List;

public record TaskExecutionResponse(
        String conversationId,
        String taskType,
        String goal,
        boolean success,
        List<TaskExecutionStepResult> steps,
        String finalDocument,
        String pdfPath,
        String summary,
        List<RagSource> sources
) {
    public TaskExecutionResponse(
            String conversationId,
            String taskType,
            String goal,
            boolean success,
            List<TaskExecutionStepResult> steps,
            String finalDocument,
            String pdfPath,
            String summary
    ) {
        this(conversationId, taskType, goal, success, steps, finalDocument, pdfPath, summary, List.of());
    }
}
