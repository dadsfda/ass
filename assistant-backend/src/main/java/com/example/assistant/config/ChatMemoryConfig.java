package com.example.assistant.config;

import com.example.assistant.infrastructure.memory.InMemoryChatMemoryRepository;
import com.example.assistant.infrastructure.memory.RedisChatMemoryRepository;
import com.example.assistant.domain.chat.ChatHistoryRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;

@Configuration
public class ChatMemoryConfig {

    @Bean
    public ChatMemoryRepository chatMemoryRepository(StringRedisTemplate redisTemplate,
                                                     ObjectMapper objectMapper,
                                                     ChatHistoryRepository chatHistoryRepository,
                                                     @Value("${assistant.chat-memory.repository:auto}") String repositoryType,
                                                     @Value("${assistant.chat-memory.ttl:7d}") Duration ttl) {
        if ("in-memory".equalsIgnoreCase(repositoryType)) {
            return new InMemoryChatMemoryRepository();
        }
        return new RedisChatMemoryRepository(redisTemplate, objectMapper, ttl, chatHistoryRepository);
    }

    @Bean
    public ChatMemory chatMemory(ChatMemoryRepository chatMemoryRepository,
                                 @Value("${assistant.chat-memory.max-messages:20}") int maxMessages) {
        return MessageWindowChatMemory.builder()
                .chatMemoryRepository(chatMemoryRepository)
                .maxMessages(maxMessages)
                .build();
    }

    @Bean
    public MessageChatMemoryAdvisor messageChatMemoryAdvisor(ChatMemory chatMemory) {
        return MessageChatMemoryAdvisor.builder(chatMemory)
                .conversationId("default")
                .build();
    }
}
