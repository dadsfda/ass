package com.example.assistant.application;

import com.example.assistant.domain.chat.ActionDecision;
import com.example.assistant.domain.chat.ActionType;
import com.example.assistant.domain.chat.ChatResponse;
import com.example.assistant.domain.chat.Observation;
import com.example.assistant.domain.chat.ObservationStatus;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class ActionExecutor {

    private final RagChatApplicationService ragChatApplicationService;
    private final ToolChatApplicationService toolChatApplicationService;

    public ActionExecutor(RagChatApplicationService ragChatApplicationService,
                          ToolChatApplicationService toolChatApplicationService) {
        this.ragChatApplicationService = ragChatApplicationService;
        this.toolChatApplicationService = toolChatApplicationService;
    }

    public Observation execute(ActionDecision decision, String conversationId) {
        long startedAt = System.currentTimeMillis();
        try {
            return switch (decision.actionType()) {
                case RAG -> toObservation(decision, ragChatApplicationService.chat(decision.input(), conversationId), startedAt);
                case TOOL -> toObservation(decision, toolChatApplicationService.chat(decision.input(), conversationId), startedAt);
                case GENERAL -> toObservation(decision, new ChatResponse(conversationId, decision.input(), List.of()), startedAt);
                default -> throw new IllegalStateException("不支持的动作类型: " + decision.actionType());
            };
        } catch (RuntimeException exception) {
            return new Observation(
                    decision.round(),
                    decision.actionType(),
                    ObservationStatus.FAILED,
                    "",
                    List.of(),
                    exception.getMessage(),
                    System.currentTimeMillis() - startedAt
            );
        }
    }

    private Observation toObservation(ActionDecision decision, ChatResponse response, long startedAt) {
        String content = response.content() == null ? "" : response.content();
        ObservationStatus status = content.trim().isBlank() ? ObservationStatus.EMPTY : ObservationStatus.SUCCESS;
        return new Observation(
                decision.round(),
                decision.actionType(),
                status,
                content,
                response.sources(),
                null,
                System.currentTimeMillis() - startedAt
        );
    }
}
