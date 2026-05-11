package com.example.assistant.application;

public interface AssistantDispatchDecisionMaker {

    AssistantDispatchDecision decide(String message, String conversationId);
}
