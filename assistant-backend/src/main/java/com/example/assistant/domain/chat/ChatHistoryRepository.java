package com.example.assistant.domain.chat;

import org.springframework.ai.chat.messages.Message;

import java.util.List;

public interface ChatHistoryRepository {

    void ensureSession(String sessionId, String title);

    void appendMessage(String sessionId, String role, String content, String metadataJson);

    List<ChatSessionSummary> findSessions();

    List<PersistedChatMessage> findMessages(String sessionId);

    List<Message> findRecentMessagesForMemory(String sessionId, int limit);

    void deleteSession(String sessionId);
}
