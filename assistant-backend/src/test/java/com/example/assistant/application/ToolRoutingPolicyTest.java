package com.example.assistant.application;

import com.example.assistant.infrastructure.prompt.PromptTemplateLoader;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;

import static org.assertj.core.api.Assertions.assertThat;

class ToolRoutingPolicyTest {

    private final ToolRoutingPolicy policy = new ToolRoutingPolicy(new PromptTemplateLoader(new DefaultResourceLoader()));

    @Test
    void shouldBuildSearchPromptForLatestQuestion() {
        String prompt = policy.buildSystemPrompt("今天杭州天气怎么样");

        assertThat(prompt).contains("优先调用搜索工具");
        assertThat(prompt).contains("实时信息");
    }

    @Test
    void shouldBuildSearchPromptForTravelAttractionInformation() {
        String prompt = policy.buildSystemPrompt("搜集重庆热门旅游景点开放时间、门票和交通方式");

        assertThat(prompt).contains("优先调用搜索工具");
        assertThat(prompt).contains("实时信息");
    }

    @Test
    void shouldReturnBlankPromptForPureOfflineQuestion() {
        String prompt = policy.buildSystemPrompt("请帮我润色这段自我介绍");

        assertThat(prompt).isBlank();
    }
}
