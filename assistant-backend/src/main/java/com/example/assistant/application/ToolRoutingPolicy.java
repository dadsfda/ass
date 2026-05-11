package com.example.assistant.application;

import com.example.assistant.infrastructure.prompt.PromptTemplateLoader;
import org.springframework.stereotype.Component;

@Component
public class ToolRoutingPolicy {

    static final String SEARCH_PROMPT_RESOURCE = "prompts/tool-search-preferred-system.txt";

    private final PromptTemplateLoader promptTemplateLoader;

    public ToolRoutingPolicy(PromptTemplateLoader promptTemplateLoader) {
        this.promptTemplateLoader = promptTemplateLoader;
    }

    public String buildSystemPrompt(String message) {
        if (!shouldPreferSearch(message)) {
            return "";
        }
        return promptTemplateLoader.load(SEARCH_PROMPT_RESOURCE);
    }

    boolean shouldPreferSearch(String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        String normalized = message.toLowerCase();
        return containsAny(normalized,
                "今天", "现在", "最新", "最近", "实时", "刚刚", "目前",
                "天气", "新闻", "热搜", "股价", "价格", "汇率", "日期", "时间",
                "搜索", "查一个", "查一查", "官网", "网页", "联网",
                "旅游", "景点", "开放时间", "门票", "交通方式", "游览建议", "攻略");
    }

    private boolean containsAny(String message, String... keywords) {
        for (String keyword : keywords) {
            if (message.contains(keyword)) {
                return true;
            }
        }
        return false;
    }
}
