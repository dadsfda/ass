package com.example.assistant.application;

import com.example.assistant.domain.chat.ChatResponse;
import com.example.assistant.domain.chat.ChatStreamChunk;
import com.example.assistant.domain.chat.ChatStreamEvent;
import com.example.assistant.domain.chat.TaskExecutionResponse;
import com.example.assistant.domain.chat.TaskPlanResponse;
import com.example.assistant.domain.chat.TaskExecutionStreamEvent;
import reactor.core.publisher.Flux;
import org.springframework.stereotype.Service;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Service
public class AssistantOrchestratorService {

    private final Map<AssistantSceneType, AssistantScene> assistantScenes;
    private final AssistantPromptPolicy assistantPromptPolicy;
    private final AssistantDispatchDecisionMaker assistantDispatchDecisionMaker;
    private final ConversationContextService conversationContextService;
    private final TaskPlanningApplicationService taskPlanningApplicationService;
    private final TaskExecutionApplicationService taskExecutionApplicationService;

    public AssistantOrchestratorService(List<AssistantScene> assistantScenes,
                                        AssistantPromptPolicy assistantPromptPolicy,
                                        AssistantDispatchDecisionMaker assistantDispatchDecisionMaker,
                                        ConversationContextService conversationContextService,
                                        TaskPlanningApplicationService taskPlanningApplicationService,
                                        TaskExecutionApplicationService taskExecutionApplicationService) {
        this.assistantPromptPolicy = assistantPromptPolicy;
        this.assistantDispatchDecisionMaker = assistantDispatchDecisionMaker;
        this.conversationContextService = conversationContextService;
        this.taskPlanningApplicationService = taskPlanningApplicationService;
        this.taskExecutionApplicationService = taskExecutionApplicationService;
        this.assistantScenes = new EnumMap<>(AssistantSceneType.class);
        for (AssistantScene assistantScene : assistantScenes) {
            this.assistantScenes.put(assistantScene.type(), assistantScene);
        }
    }

    public ChatResponse chat(String message, String conversationId) {
        AssistantDecision decision = decide(message, conversationId);
        if (decision.complexTask()) {
            TaskPlanResponse planResponse = taskPlanningApplicationService.plan(
                    conversationContextService.buildPlanningInput(message, decision.conversationId()),
                    decision.conversationId()
            );
            TaskExecutionResponse response = taskExecutionApplicationService.execute(planResponse);
            String content = buildPlanMessage(planResponse)
                    + "\n\n"
                    + taskExecutionApplicationService.buildAssistantContent(response);
            return new ChatResponse(response.conversationId(), content);
        }
        AssistantScene assistantScene = assistantScenes.get(decision.sceneType());
        if (assistantScene == null) {
            throw new IllegalStateException("未找到可用的场景秘书: " + decision.sceneType());
        }
        String systemPrompt = assistantPromptPolicy.buildDispatchSystemPrompt(decision.sceneType());
        return assistantScene.chat(message, decision.conversationId(), systemPrompt);
    }

    public ChatStreamChunk streamChat(String message, String conversationId) {
        AssistantDecision decision = decide(message, conversationId);
        if (decision.complexTask()) {
            TaskPlanResponse planResponse = taskPlanningApplicationService.plan(
                    conversationContextService.buildPlanningInput(message, decision.conversationId()),
                    decision.conversationId()
            );
            Flux<ChatStreamEvent> events = Flux.concat(
                    Flux.just(ChatStreamEvent.plan(buildPlanMessage(planResponse))),
                    taskExecutionApplicationService.streamExecute(planResponse)
                            .flatMap(this::toStreamEvent)
            );
            return new ChatStreamChunk(planResponse.conversationId(), events);
        }

        AssistantScene assistantScene = assistantScenes.get(decision.sceneType());
        if (assistantScene == null) {
            throw new IllegalStateException("未找到可用的场景秘书: " + decision.sceneType());
        }

        String systemPrompt = assistantPromptPolicy.buildDispatchSystemPrompt(decision.sceneType());
        return assistantScene.streamChat(message, decision.conversationId(), systemPrompt);
    }

    private AssistantDecision decide(String message, String conversationId) {
        String actualConversationId = conversationId == null || conversationId.isBlank() ? "dispatch" : conversationId;
        AssistantDispatchDecision dispatchDecision =
                assistantDispatchDecisionMaker.decide(message, actualConversationId);
        return new AssistantDecision(
                actualConversationId,
                dispatchDecision.capabilityType(),
                dispatchDecision.isComplexTask()
        );
    }

    private String buildPlanMessage(TaskPlanResponse planResponse) {
        if (planResponse.steps() == null || planResponse.steps().isEmpty()) {
            return "我将按以下步骤处理：先理解你的需求，再逐步执行并返回结果。";
        }
        return "我将按以下步骤处理："
                + String.join("，", planResponse.steps())
                + "。";
    }

    private Flux<ChatStreamEvent> toStreamEvent(TaskExecutionStreamEvent event) {
        if ("status".equals(event.kind())) {
            return Flux.just(ChatStreamEvent.status(
                    event.message(),
                    event.stage(),
                    event.status(),
                    event.round(),
                    event.actionType(),
                    event.observationStatus(),
                    event.toolName(),
                    event.durationMs(),
                    event.errorMessage()
            ));
        }
        if ("done".equals(event.kind()) && event.result() != null) {
            if (event.result().finalDocument() != null && !event.result().finalDocument().isBlank()) {
                Flux<ChatStreamEvent> documentEvent = Flux.just(
                        ChatStreamEvent.document(event.result().finalDocument())
                );
                if (event.result().sources() != null && !event.result().sources().isEmpty()) {
                    documentEvent = documentEvent.concatWith(Flux.just(ChatStreamEvent.sources(event.result().sources())));
                }
                if (event.result().pdfPath() != null && !event.result().pdfPath().isBlank()) {
                    return Flux.concat(
                            documentEvent,
                            Flux.just(ChatStreamEvent.delta("\n\nPDF 输出：" + event.result().pdfPath()))
                    );
                }
                return documentEvent;
            }
            Flux<ChatStreamEvent> answerEvent = Flux.just(ChatStreamEvent.delta(
                    taskExecutionApplicationService.buildAssistantContent(event.result())
            ));
            if (event.result().sources() != null && !event.result().sources().isEmpty()) {
                return answerEvent.concatWith(Flux.just(ChatStreamEvent.sources(event.result().sources())));
            }
            return answerEvent;
        }
        return Flux.empty();
    }

    private record AssistantDecision(String conversationId,
                                     AssistantSceneType sceneType,
                                     boolean complexTask) {
    }
}
