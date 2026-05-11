package com.example.assistant.infrastructure.memory;

import com.example.assistant.domain.chat.ChatHistoryRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class RedisChatMemoryRepository implements ChatMemoryRepository {

    static final String CONVERSATION_IDS_KEY = "chat:memory:conversation-ids";
    private static final String CONVERSATION_KEY_PREFIX = "chat:memory:";
    private static final TypeReference<List<StoredMessage>> STORED_MESSAGES_TYPE = new TypeReference<>() {
    };

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final Duration ttl;
    private final ChatHistoryRepository chatHistoryRepository;

    public RedisChatMemoryRepository(StringRedisTemplate redisTemplate, ObjectMapper objectMapper) {
        this(redisTemplate, objectMapper, Duration.ofDays(7), null);
    }

    public RedisChatMemoryRepository(StringRedisTemplate redisTemplate,
                                     ObjectMapper objectMapper,
                                     Duration ttl,
                                     ChatHistoryRepository chatHistoryRepository) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.ttl = ttl;
        this.chatHistoryRepository = chatHistoryRepository;
    }

    @Override
    public List<String> findConversationIds() {
        SetOperations<String, String> setOperations = redisTemplate.opsForSet();
        Set<String> members = setOperations.members(CONVERSATION_IDS_KEY);
        if (members == null || members.isEmpty()) {
            return List.of();
        }
        return List.copyOf(members);
    }

    @Override
    public List<Message> findByConversationId(String conversationId) {
        String json = redisTemplate.opsForValue().get(conversationKey(conversationId));
        if (json == null || json.isBlank()) {
            if (chatHistoryRepository != null) {
                List<Message> recentMessages = chatHistoryRepository.findRecentMessagesForMemory(conversationId, 20);
                if (!recentMessages.isEmpty()) {
                    saveAll(conversationId, recentMessages);
                    return recentMessages;
                }
            }
            return List.of();
        }
        return deserializeMessages(json);
    }

    @Override
    public void saveAll(String conversationId, List<Message> messages) {
        String json = serializeMessages(messages);
        ValueOperations<String, String> valueOperations = redisTemplate.opsForValue();
        valueOperations.set(conversationKey(conversationId), json, ttl);
        redisTemplate.opsForSet().add(CONVERSATION_IDS_KEY, conversationId);
        redisTemplate.expire(CONVERSATION_IDS_KEY, ttl);
    }

    @Override
    public void deleteByConversationId(String conversationId) {
        redisTemplate.delete(conversationKey(conversationId));
        redisTemplate.opsForSet().remove(CONVERSATION_IDS_KEY, conversationId);
    }

    String serializeMessages(List<Message> messages) {
        List<StoredMessage> storedMessages = messages.stream().map(this::toStoredMessage).toList();
        try {
            return objectMapper.writeValueAsString(storedMessages);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize chat memory messages", e);
        }
    }

    List<Message> deserializeMessages(String json) {
        try {
            List<StoredMessage> storedMessages = objectMapper.readValue(json, STORED_MESSAGES_TYPE);
            return storedMessages.stream().map(this::toMessage).toList();
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to deserialize chat memory messages", e);
        }
    }

    private StoredMessage toStoredMessage(Message message) {
        Map<String, Object> metadata = message instanceof org.springframework.ai.chat.messages.AbstractMessage abstractMessage
                ? abstractMessage.getMetadata()
                : Map.of();
        if (message instanceof AssistantMessage assistantMessage) {
            List<StoredToolCall> toolCalls = assistantMessage.getToolCalls().stream()
                    .map(toolCall -> new StoredToolCall(toolCall.id(), toolCall.type(), toolCall.name(), toolCall.arguments()))
                    .toList();
            return new StoredMessage(
                    message.getMessageType().name(),
                    message.getText(),
                    metadata,
                    toolCalls,
                    List.of()
            );
        }
        if (message instanceof ToolResponseMessage toolResponseMessage) {
            List<StoredToolResponse> responses = toolResponseMessage.getResponses().stream()
                    .map(response -> new StoredToolResponse(response.id(), response.name(), response.responseData()))
                    .toList();
            return new StoredMessage(
                    message.getMessageType().name(),
                    message.getText(),
                    metadata,
                    List.of(),
                    responses
            );
        }
        return new StoredMessage(
                message.getMessageType().name(),
                message.getText(),
                metadata,
                List.of(),
                List.of()
        );
    }

    private Message toMessage(StoredMessage storedMessage) {
        MessageType messageType = MessageType.valueOf(storedMessage.type());
        Map<String, Object> metadata = storedMessage.metadata() == null ? Map.of() : storedMessage.metadata();
        return switch (messageType) {
            case USER -> UserMessage.builder()
                    .text(storedMessage.text())
                    .metadata(metadata)
                    .build();
            case SYSTEM -> SystemMessage.builder()
                    .text(storedMessage.text())
                    .metadata(metadata)
                    .build();
            case ASSISTANT -> AssistantMessage.builder()
                    .content(storedMessage.text())
                    .properties(metadata)
                    .toolCalls(toToolCalls(storedMessage.toolCalls()))
                    .build();
            case TOOL -> ToolResponseMessage.builder()
                    .metadata(metadata)
                    .responses(toToolResponses(storedMessage.toolResponses()))
                    .build();
        };
    }

    private List<AssistantMessage.ToolCall> toToolCalls(List<StoredToolCall> toolCalls) {
        if (toolCalls == null || toolCalls.isEmpty()) {
            return List.of();
        }
        return toolCalls.stream()
                .map(toolCall -> new AssistantMessage.ToolCall(toolCall.id(), toolCall.type(), toolCall.name(), toolCall.arguments()))
                .toList();
    }

    private List<ToolResponseMessage.ToolResponse> toToolResponses(List<StoredToolResponse> toolResponses) {
        if (toolResponses == null || toolResponses.isEmpty()) {
            return List.of();
        }
        return toolResponses.stream()
                .map(response -> new ToolResponseMessage.ToolResponse(response.id(), response.name(), response.responseData()))
                .toList();
    }

    private String conversationKey(String conversationId) {
        return CONVERSATION_KEY_PREFIX + conversationId;
    }

    record StoredMessage(String type, String text, Map<String, Object> metadata, List<StoredToolCall> toolCalls,
                         List<StoredToolResponse> toolResponses) {
        StoredMessage {
            metadata = metadata == null ? Collections.emptyMap() : metadata;
            toolCalls = toolCalls == null ? List.of() : toolCalls;
            toolResponses = toolResponses == null ? List.of() : toolResponses;
        }
    }

    record StoredToolCall(String id, String type, String name, String arguments) {
    }

    record StoredToolResponse(String id, String name, String responseData) {
    }
}
