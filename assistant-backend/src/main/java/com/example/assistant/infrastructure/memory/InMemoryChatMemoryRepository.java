package com.example.assistant.infrastructure.memory;

import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.messages.Message;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

public class InMemoryChatMemoryRepository implements ChatMemoryRepository {

    private final ConcurrentMap<String, List<Message>> storage = new ConcurrentHashMap<>();

    @Override
    public List<String> findConversationIds() {
        return storage.keySet().stream().sorted().toList();
    }

    @Override
    public List<Message> findByConversationId(String conversationId) {
        List<Message> messages = storage.get(conversationId);
        if (messages == null || messages.isEmpty()) {
            return List.of();
        }
        return List.copyOf(messages);
    }

    @Override
    public void saveAll(String conversationId, List<Message> messages) {
        storage.put(conversationId, new ArrayList<>(messages));
    }

    @Override
    public void deleteByConversationId(String conversationId) {
        storage.remove(conversationId);
    }
}
