package com.example.assistant.config;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DashScopeChatModelConfigTest {

    @Test
    void shouldCreateChatModelWhenApiKeyPresent() {
        DashScopeChatModelConfig config = new DashScopeChatModelConfig();

        ChatModel chatModel = config.chatModel("test-api-key");

        assertThat(chatModel).isNotNull();
    }

    @Test
    void shouldRejectBlankApiKey() {
        DashScopeChatModelConfig config = new DashScopeChatModelConfig();

        assertThatThrownBy(() -> config.chatModel(" "))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Missing DashScope API key");
    }
}
