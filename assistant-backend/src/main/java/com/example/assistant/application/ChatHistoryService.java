package com.example.assistant.application;

import com.example.assistant.domain.chat.ChatHistoryRepository;
import com.example.assistant.domain.chat.ChatSessionSummary;
import com.example.assistant.domain.chat.PersistedChatMessage;
import com.example.assistant.domain.rag.RagSource;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class ChatHistoryService {

    private static final int TITLE_MAX_LENGTH = 30;

    private final ChatHistoryRepository chatHistoryRepository;
    private final ChatMemoryRepository chatMemoryRepository;
    private final ObjectMapper objectMapper;

    public ChatHistoryService(ChatHistoryRepository chatHistoryRepository,
                              ChatMemoryRepository chatMemoryRepository,
                              ObjectMapper objectMapper) {
        this.chatHistoryRepository = chatHistoryRepository;
        this.chatMemoryRepository = chatMemoryRepository;
        this.objectMapper = objectMapper;
    }

    public void recordUserMessage(String sessionId, String content) {
        if (isBlank(sessionId) || isBlank(content)) {
            return;
        }
        chatHistoryRepository.ensureSession(sessionId, buildTitle(content));
        chatHistoryRepository.appendMessage(sessionId, "user", content.trim(), "{}");
    }

    public void recordAssistantMessage(String sessionId, String content) {
        recordAssistantMessage(sessionId, content, List.of());
    }

    public void recordAssistantMessage(String sessionId, String content, List<RagSource> sources) {
        if (isBlank(sessionId) || isBlank(content)) {
            return;
        }
        chatHistoryRepository.ensureSession(sessionId, "新会话");
        chatHistoryRepository.appendMessage(sessionId, "assistant", content.trim(), buildMetadata(sources));
    }

    public List<ChatSessionSummary> listSessions() {
        return chatHistoryRepository.findSessions();
    }

    public List<PersistedChatMessage> listMessages(String sessionId) {
        if (isBlank(sessionId)) {
            return List.of();
        }
        return chatHistoryRepository.findMessages(sessionId);
    }

    public void deleteSession(String sessionId) {
        if (isBlank(sessionId)) {
            return;
        }
        chatHistoryRepository.deleteSession(sessionId);
        chatMemoryRepository.deleteByConversationId(sessionId);
    }

    private String buildTitle(String content) {
        String normalized = content.trim().replaceAll("\\s+", " ");
        if (normalized.length() <= TITLE_MAX_LENGTH) {
            return normalized;
        }
        return normalized.substring(0, TITLE_MAX_LENGTH);
    }

    private String buildMetadata(List<RagSource> sources) {
        if (sources == null || sources.isEmpty()) {
            return "{}";
        }
        try {
            return objectMapper.writeValueAsString(Map.of("sources", sources));
        } catch (JsonProcessingException exception) {
            return "{}";
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
