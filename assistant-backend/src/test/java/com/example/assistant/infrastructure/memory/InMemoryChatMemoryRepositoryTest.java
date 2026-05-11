package com.example.assistant.infrastructure.memory;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InMemoryChatMemoryRepositoryTest {

    private final InMemoryChatMemoryRepository repository = new InMemoryChatMemoryRepository();

    @Test
    void shouldSaveAndLoadConversationMessages() {
        Message firstMessage = new UserMessage("你好");
        Message secondMessage = new UserMessage("再见");

        repository.saveAll("c1", List.of(firstMessage, secondMessage));

        assertThat(repository.findConversationIds()).containsExactly("c1");
        assertThat(repository.findByConversationId("c1"))
                .extracting(Message::getText)
                .containsExactly("你好", "再见");
    }

    @Test
    void shouldDeleteConversationMessages() {
        repository.saveAll("c2", List.of(new UserMessage("测试")));

        repository.deleteByConversationId("c2");

        assertThat(repository.findByConversationId("c2")).isEmpty();
        assertThat(repository.findConversationIds()).doesNotContain("c2");
    }

    @Test
    void shouldWriteRedisMemoryWithTtl() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> valueOperations = mock(ValueOperations.class);
        @SuppressWarnings("unchecked")
        SetOperations<String, String> setOperations = mock(SetOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        RedisChatMemoryRepository redisRepository = new RedisChatMemoryRepository(
                redisTemplate,
                new ObjectMapper(),
                Duration.ofDays(7),
                null
        );

        redisRepository.saveAll("c-ttl", List.of(new UserMessage("你好")));

        verify(valueOperations).set(eq("chat:memory:c-ttl"), anyString(), eq(Duration.ofDays(7)));
        verify(redisTemplate).expire(RedisChatMemoryRepository.CONVERSATION_IDS_KEY, Duration.ofDays(7));
    }
}
