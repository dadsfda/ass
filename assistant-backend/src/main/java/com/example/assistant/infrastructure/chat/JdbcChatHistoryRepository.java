package com.example.assistant.infrastructure.chat;

import com.example.assistant.domain.chat.ChatHistoryRepository;
import com.example.assistant.domain.chat.ChatSessionSummary;
import com.example.assistant.domain.chat.PersistedChatMessage;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Collections;
import java.util.List;

@Repository
public class JdbcChatHistoryRepository implements ChatHistoryRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcChatHistoryRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void ensureSession(String sessionId, String title) {
        jdbcTemplate.update("""
                        INSERT INTO chat_sessions (id, title, status, created_at, updated_at, last_message_at)
                        VALUES (?, ?, 'active', NOW(), NOW(), NOW())
                        ON DUPLICATE KEY UPDATE
                            updated_at = NOW(),
                            last_message_at = NOW()
                        """,
                sessionId,
                title
        );
    }

    @Override
    public void appendMessage(String sessionId, String role, String content, String metadataJson) {
        jdbcTemplate.update("""
                        INSERT INTO chat_messages (session_id, role, content, metadata_json, created_at)
                        VALUES (?, ?, ?, ?, NOW())
                        """,
                sessionId,
                role,
                content,
                metadataJson
        );
        jdbcTemplate.update("""
                        UPDATE chat_sessions
                        SET updated_at = NOW(), last_message_at = NOW()
                        WHERE id = ?
                        """,
                sessionId
        );
    }

    @Override
    public List<ChatSessionSummary> findSessions() {
        return jdbcTemplate.query("""
                        SELECT id, title, status, created_at, updated_at, last_message_at
                        FROM chat_sessions
                        ORDER BY last_message_at DESC, updated_at DESC
                        """,
                (rs, rowNum) -> new ChatSessionSummary(
                        rs.getString("id"),
                        rs.getString("title"),
                        rs.getString("status"),
                        rs.getTimestamp("created_at").toLocalDateTime(),
                        rs.getTimestamp("updated_at").toLocalDateTime(),
                        rs.getTimestamp("last_message_at").toLocalDateTime()
                )
        );
    }

    @Override
    public List<PersistedChatMessage> findMessages(String sessionId) {
        return jdbcTemplate.query("""
                        SELECT id, session_id, role, content, metadata_json, created_at
                        FROM chat_messages
                        WHERE session_id = ?
                        ORDER BY id ASC
                        """,
                (rs, rowNum) -> new PersistedChatMessage(
                        rs.getLong("id"),
                        rs.getString("session_id"),
                        rs.getString("role"),
                        rs.getString("content"),
                        rs.getString("metadata_json"),
                        rs.getTimestamp("created_at").toLocalDateTime()
                ),
                sessionId
        );
    }

    @Override
    public List<Message> findRecentMessagesForMemory(String sessionId, int limit) {
        List<PersistedChatMessage> messages = jdbcTemplate.query("""
                        SELECT id, session_id, role, content, metadata_json, created_at
                        FROM chat_messages
                        WHERE session_id = ? AND role IN ('user', 'assistant', 'system')
                        ORDER BY id DESC
                        LIMIT ?
                        """,
                (rs, rowNum) -> new PersistedChatMessage(
                        rs.getLong("id"),
                        rs.getString("session_id"),
                        rs.getString("role"),
                        rs.getString("content"),
                        rs.getString("metadata_json"),
                        rs.getTimestamp("created_at").toLocalDateTime()
                ),
                sessionId,
                limit
        );
        Collections.reverse(messages);
        return messages.stream()
                .map(this::toMemoryMessage)
                .toList();
    }

    @Override
    public void deleteSession(String sessionId) {
        jdbcTemplate.update("DELETE FROM chat_sessions WHERE id = ?", sessionId);
    }

    private Message toMemoryMessage(PersistedChatMessage message) {
        return switch (message.role()) {
            case "assistant" -> AssistantMessage.builder().content(message.content()).build();
            case "system" -> SystemMessage.builder().text(message.content()).build();
            default -> UserMessage.builder().text(message.content()).build();
        };
    }
}
