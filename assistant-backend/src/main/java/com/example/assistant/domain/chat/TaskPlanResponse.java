package com.example.assistant.domain.chat;

import java.util.List;

public record TaskPlanResponse(
        String conversationId,
        String taskType,
        String goal,
        List<String> steps,
        List<String> recommendedSceneOrder,
        String finalOutputType
) {
}
