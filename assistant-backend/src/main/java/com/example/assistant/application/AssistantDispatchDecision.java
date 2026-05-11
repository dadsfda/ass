package com.example.assistant.application;

public record AssistantDispatchDecision(
        String interactionType,
        AssistantSceneType capabilityType,
        String reason
) {
    public boolean isComplexTask() {
        return "complex_task".equalsIgnoreCase(interactionType);
    }

    public boolean isSimpleChat() {
        return "simple_chat".equalsIgnoreCase(interactionType);
    }
}
