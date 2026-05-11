package com.example.assistant.application;

import com.example.assistant.domain.chat.ChatResponse;
import com.example.assistant.domain.chat.TaskPlanResponse;
import com.example.assistant.infrastructure.prompt.PromptTemplateLoader;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class TaskPlanningApplicationService implements AssistantScene {

    private static final String TASK_PLANNING_PROMPT_RESOURCE = "prompts/task-planning-system.txt";

    private final ChatClient chatClient;
    private final PromptTemplateLoader promptTemplateLoader;
    private final ObjectMapper objectMapper;

    @Autowired
    public TaskPlanningApplicationService(ChatClient chatClient,
                                          PromptTemplateLoader promptTemplateLoader,
                                          ObjectMapper objectMapper) {
        this.chatClient = chatClient;
        this.promptTemplateLoader = promptTemplateLoader;
        this.objectMapper = objectMapper;
    }

    TaskPlanningApplicationService(ChatClient chatClient) {
        this(chatClient, null, new ObjectMapper());
    }

    public TaskPlanResponse plan(String message, String conversationId) {
        String actualConversationId = conversationId == null || conversationId.isBlank() ? "default-plan" : conversationId;
        String content = chatClient.prompt()
                .system(loadPlanningPrompt())
                .user(message)
                .call()
                .content();
        return parsePlanResponse(actualConversationId, content);
    }

    @Override
    public ChatResponse chat(String message, String conversationId) {
        return chat(message, conversationId, "");
    }

    @Override
    public ChatResponse chat(String message, String conversationId, String systemPrompt) {
        TaskPlanResponse response = plan(message, conversationId);
        String summary = buildPlanSummary(response);
        return new ChatResponse(response.conversationId(), summary);
    }

    @Override
    public AssistantSceneType type() {
        return AssistantSceneType.TASK_PLANNING;
    }

    private String loadPlanningPrompt() {
        if (promptTemplateLoader == null) {
            return """
                    你是一名任务规划秘书。
                    请根据用户请求输出 JSON，包含 taskType、goal、steps、recommendedSceneOrder、finalOutputType。
                    """;
        }
        return promptTemplateLoader.load(TASK_PLANNING_PROMPT_RESOURCE);
    }

    private TaskPlanResponse parsePlanResponse(String conversationId, String content) {
        try {
            RawTaskPlanResponse response = objectMapper.readValue(content, RawTaskPlanResponse.class);
            return new TaskPlanResponse(
                    conversationId,
                    response.taskType(),
                    response.goal(),
                    defaultList(response.steps()),
                    defaultList(response.recommendedSceneOrder()),
                    response.finalOutputType());
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("任务规划结果解析失败", exception);
        }
    }

    private List<String> defaultList(List<String> values) {
        return values == null ? List.of() : values;
    }

    private String buildPlanSummary(TaskPlanResponse response) {
        StringBuilder builder = new StringBuilder();
        builder.append("任务类型：").append(response.taskType()).append("\n");
        builder.append("任务目标：").append(response.goal()).append("\n");
        builder.append("执行步骤：\n");
        for (int index = 0; index < response.steps().size(); index++) {
            builder.append(index + 1).append(". ").append(response.steps().get(index)).append("\n");
        }
        builder.append("建议场景顺序：").append(String.join(" -> ", response.recommendedSceneOrder())).append("\n");
        builder.append("最终输出：").append(response.finalOutputType());
        return builder.toString().trim();
    }

    private record RawTaskPlanResponse(
            String taskType,
            String goal,
            List<String> steps,
            List<String> recommendedSceneOrder,
            String finalOutputType
    ) {
    }
}
