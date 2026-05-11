package com.example.assistant.application;

import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ConversationContextService {

    private final ChatMemoryRepository chatMemoryRepository;

    public ConversationContextService(ChatMemoryRepository chatMemoryRepository) {
        this.chatMemoryRepository = chatMemoryRepository;
    }

    public String buildDecisionInput(String message, String conversationId) {
        return buildContextEnvelope(message, conversationId, """
                你正在做主秘书的内部任务分流判断。
                请结合当前请求和最近真实对话上下文理解用户意图。
                """);
    }

    public String buildPlanningInput(String message, String conversationId) {
        return buildContextEnvelope(message, conversationId, """
                你正在做复杂任务规划。
                请结合当前请求和最近真实对话上下文理解这次任务的完整目标、输入材料和最终交付。
                """);
    }

    private String buildContextEnvelope(String message, String conversationId, String instruction) {
        String actualConversationId = conversationId == null || conversationId.isBlank() ? "default" : conversationId;
        String history = formatMessages(chatMemoryRepository.findByConversationId(actualConversationId));
        if (history.isBlank()) {
            return """
                    %s

                    当前用户请求：
                    %s
                    """.formatted(instruction.trim(), message == null ? "" : message.trim());
        }
        return """
                %s

                当前用户请求：
                %s

                最近对话上下文：
                %s
                """.formatted(
                instruction.trim(),
                message == null ? "" : message.trim(),
                history
        );
    }

    private String formatMessages(List<Message> messages) {
        if (messages == null || messages.isEmpty()) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        for (Message message : messages) {
            if (message == null || message.getText() == null || message.getText().isBlank()) {
                continue;
            }
            String role = mapRole(message.getMessageType());
            if (role == null) {
                continue;
            }
            builder.append(role)
                    .append("：")
                    .append(message.getText().trim())
                    .append("\n");
        }
        return builder.toString().trim();
    }

    private String mapRole(MessageType messageType) {
        if (messageType == null) {
            return null;
        }
        return switch (messageType) {
            case USER -> "用户";
            case ASSISTANT -> "秘书";
            case SYSTEM -> "系统";
            case TOOL -> "工具";
        };
    }
}
