package com.example.assistant.infrastructure.prompt;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PromptTemplateLoaderTest {

    private final PromptTemplateLoader loader = new PromptTemplateLoader(new DefaultResourceLoader());

    @Test
    void shouldLoadPromptFromResources() {
        String prompt = loader.load("prompts/tool-search-preferred-system.txt");

        assertThat(prompt).contains("优先调用搜索工具");
        assertThat(prompt).contains("不要编造答案");
    }

    @Test
    void shouldFailWhenPromptDoesNotExist() {
        assertThatThrownBy(() -> loader.load("prompts/not-found.txt"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Prompt resource not found");
    }
}
