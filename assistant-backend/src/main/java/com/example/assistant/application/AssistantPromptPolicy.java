package com.example.assistant.application;

import com.example.assistant.infrastructure.prompt.PromptTemplateLoader;
import org.springframework.stereotype.Component;

@Component
public class AssistantPromptPolicy {

    static final String DISPATCH_PROMPT_RESOURCE = "prompts/orchestrator-system.txt";

    private final PromptTemplateLoader promptTemplateLoader;

    public AssistantPromptPolicy(PromptTemplateLoader promptTemplateLoader) {
        this.promptTemplateLoader = promptTemplateLoader;
    }

    public String buildDispatchSystemPrompt(AssistantSceneType sceneType) {
        String basePrompt = promptTemplateLoader.load(DISPATCH_PROMPT_RESOURCE).trim();
        return basePrompt + "\n\n当前已选择场景：" + describeScene(sceneType) + "。";
    }

    private String describeScene(AssistantSceneType sceneType) {
        return switch (sceneType) {
            case GENERAL -> "通用对话秘书，请直接给出清晰、自然、简洁的回答";
            case RAG -> "知识库秘书，请优先依据检索到的知识内容作答，不要脱离资料编造";
            case TOOL -> "工具秘书，请在需要实时或外部信息时优先使用工具结果作答";
            case TASK_PLANNING -> "任务规划秘书，请优先输出清晰的目标、步骤和推荐执行顺序";
        };
    }
}
