package com.example.assistant.application;

import com.example.assistant.infrastructure.prompt.PromptTemplateLoader;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;

import static org.assertj.core.api.Assertions.assertThat;

class AssistantPromptPolicyTest {

    private final AssistantPromptPolicy policy =
            new AssistantPromptPolicy(new PromptTemplateLoader(new DefaultResourceLoader()));

    @Test
    void shouldBuildDispatchPromptForToolScene() {
        String prompt = policy.buildDispatchSystemPrompt(AssistantSceneType.TOOL);

        assertThat(prompt).contains("主秘书 + 场景秘书");
        assertThat(prompt).contains("当前已选择场景：工具秘书");
    }
}
