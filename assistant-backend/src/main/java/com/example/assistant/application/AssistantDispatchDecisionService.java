package com.example.assistant.application;

import com.example.assistant.advisor.MyLoggerAdvisor;
import com.example.assistant.infrastructure.prompt.PromptTemplateLoader;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class AssistantDispatchDecisionService implements AssistantDispatchDecisionMaker {

    private static final String DISPATCH_DECISION_PROMPT_RESOURCE = "prompts/dispatch-decision-system.txt";

    private final ChatClient chatClient;
    private final ObjectMapper objectMapper;
    private final MyLoggerAdvisor myLoggerAdvisor;
    private final PromptTemplateLoader promptTemplateLoader;
    private final ConversationContextService conversationContextService;

    @Autowired
    public AssistantDispatchDecisionService(ChatClient chatClient,
                                            ObjectMapper objectMapper,
                                            MyLoggerAdvisor myLoggerAdvisor,
                                            PromptTemplateLoader promptTemplateLoader,
                                            ConversationContextService conversationContextService) {
        this.chatClient = chatClient;
        this.objectMapper = objectMapper;
        this.myLoggerAdvisor = myLoggerAdvisor;
        this.promptTemplateLoader = promptTemplateLoader;
        this.conversationContextService = conversationContextService;
    }

    AssistantDispatchDecisionService(ChatClient chatClient,
                                     ObjectMapper objectMapper,
                                     MyLoggerAdvisor myLoggerAdvisor,
                                     ConversationContextService conversationContextService) {
        this(chatClient, objectMapper, myLoggerAdvisor, null, conversationContextService);
    }

    @Override
    public AssistantDispatchDecision decide(String message, String conversationId) {
        String actualConversationId = conversationId == null || conversationId.isBlank() ? "dispatch" : conversationId;
        String content = chatClient.prompt()
                .system(loadDecisionPrompt())
                .user(conversationContextService.buildDecisionInput(message, actualConversationId))
                .advisors(spec -> spec
                        .advisors(myLoggerAdvisor))
                .call()
                .content();
        return parseDecision(content);
    }

    private String loadDecisionPrompt() {
        if (promptTemplateLoader == null) {
            return """
                    你是主秘书的分流判断器。
                    请结合当前用户问题和最近对话上下文，仅输出 JSON：
                    {
                      "interactionType": "simple_chat|complex_task",
                      "capabilityType": "GENERAL|RAG|TOOL",
                      "reason": "不超过40字的中文判断理由"
                    }
                    """;
        }
        return promptTemplateLoader.load(DISPATCH_DECISION_PROMPT_RESOURCE);
    }

    private AssistantDispatchDecision parseDecision(String content) {
        try {
            RawAssistantDispatchDecision rawDecision = objectMapper.readValue(
                    normalizeJson(content),
                    RawAssistantDispatchDecision.class
            );
            String interactionType = normalizeInteractionType(rawDecision.interactionType(), rawDecision.complexTask());
            AssistantSceneType capabilityType = normalizeCapabilityType(rawDecision.capabilityType(), rawDecision.sceneType());
            return new AssistantDispatchDecision(
                    interactionType,
                    capabilityType,
                    rawDecision.reason() == null ? "" : rawDecision.reason().trim()
            );
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("主秘书分流结果解析失败", exception);
        }
    }

    private String normalizeInteractionType(String interactionType, Boolean complexTask) {
        if (interactionType == null || interactionType.isBlank()) {
            return Boolean.TRUE.equals(complexTask) ? "complex_task" : "simple_chat";
        }
        String normalized = interactionType.trim().toLowerCase();
        if (!"simple_chat".equals(normalized) && !"complex_task".equals(normalized)) {
            throw new IllegalStateException("主秘书分流结果返回了未知 interactionType: " + interactionType);
        }
        return normalized;
    }

    private AssistantSceneType normalizeCapabilityType(String capabilityType, String legacySceneType) {
        String rawValue = capabilityType;
        if ((rawValue == null || rawValue.isBlank()) && legacySceneType != null && !legacySceneType.isBlank()) {
            rawValue = legacySceneType;
        }
        if (rawValue == null || rawValue.isBlank()) {
            return AssistantSceneType.GENERAL;
        }
        AssistantSceneType sceneType = AssistantSceneType.valueOf(rawValue.trim().toUpperCase());
        if (sceneType == AssistantSceneType.TASK_PLANNING) {
            throw new IllegalStateException("主秘书分流结果不应直接返回 TASK_PLANNING");
        }
        return sceneType;
    }

    private String normalizeJson(String content) {
        if (content == null) {
            return "";
        }
        String trimmed = content.trim();
        if (trimmed.startsWith("```")) {
            String withoutFence = trimmed.replaceFirst("^```[a-zA-Z]*\\s*", "");
            return withoutFence.replaceFirst("\\s*```$", "").trim();
        }
        return trimmed;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record RawAssistantDispatchDecision(
            String interactionType,
            String capabilityType,
            String sceneType,
            Boolean complexTask,
            String reason
    ) {
    }
}
