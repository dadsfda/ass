package com.example.assistant.application;

import com.example.assistant.infrastructure.prompt.PromptTemplateLoader;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class DocumentGenerationApplicationService {

    static final int MAX_SINGLE_MATERIAL_LENGTH = 1800;
    static final int MAX_TOTAL_MATERIAL_LENGTH = 3200;
    private static final String DOCUMENT_GENERATION_PROMPT_RESOURCE = "prompts/document-generation-system.txt";

    private final ChatClient chatClient;
    private final PromptTemplateLoader promptTemplateLoader;

    @Autowired
    public DocumentGenerationApplicationService(ChatClient chatClient,
                                                PromptTemplateLoader promptTemplateLoader) {
        this.chatClient = chatClient;
        this.promptTemplateLoader = promptTemplateLoader;
    }

    DocumentGenerationApplicationService(ChatClient chatClient) {
        this(chatClient, null);
    }

    public String generate(String taskType,
                           String goal,
                           List<String> materials,
                           String finalOutputType,
                           String conversationId) {
        return chatClient.prompt()
                .system(loadDocumentPrompt())
                .user(buildUserPrompt(taskType, goal, materials, finalOutputType, conversationId))
                .call()
                .content();
    }

    String buildUserPrompt(String taskType,
                           String goal,
                           List<String> materials,
                           String finalOutputType,
                           String conversationId) {
        StringBuilder builder = new StringBuilder();
        builder.append("任务类型：").append(defaultText(taskType, "未命名任务")).append("\n");
        builder.append("任务目标：").append(defaultText(goal, "未提供")).append("\n");
        builder.append("输出类型：").append(defaultText(finalOutputType, "REPORT")).append("\n");
        builder.append("会话ID：").append(defaultText(conversationId, "default-document")).append("\n");
        builder.append("执行材料：\n");

        List<String> compactedMaterials = compactMaterials(materials);
        if (compactedMaterials.isEmpty()) {
            builder.append("1. 暂无可用材料，请基于任务目标输出简短说明，并明确指出信息不足。\n");
        } else {
            for (int index = 0; index < compactedMaterials.size(); index++) {
                builder.append(index + 1).append(". ").append(compactedMaterials.get(index)).append("\n");
            }
        }

        builder.append("请直接输出最终文档正文，不要附加解释。");
        return builder.toString().trim();
    }

    List<String> compactMaterials(List<String> materials) {
        if (materials == null || materials.isEmpty()) {
            return List.of();
        }

        List<String> compacted = new ArrayList<>();
        int totalLength = 0;
        for (String material : materials) {
            String normalized = normalizeMaterial(material);
            if (normalized.isBlank()) {
                continue;
            }

            String truncated = truncate(normalized, MAX_SINGLE_MATERIAL_LENGTH);
            int allowedLength = MAX_TOTAL_MATERIAL_LENGTH - totalLength;
            if (allowedLength <= 0) {
                break;
            }

            String finalMaterial = truncated;
            if (truncated.length() > allowedLength) {
                finalMaterial = truncate(truncated, allowedLength);
            }

            compacted.add(finalMaterial);
            totalLength += finalMaterial.length();
            if (totalLength >= MAX_TOTAL_MATERIAL_LENGTH) {
                break;
            }
        }
        return compacted;
    }

    private String loadDocumentPrompt() {
        if (promptTemplateLoader == null) {
            return """
                    你是一名文档生成秘书。
                    请根据任务目标和执行材料，输出结构清晰、内容克制、适合直接交付的最终文档正文。
                    如果材料不足，请明确指出信息边界，不要编造事实。
                    """;
        }
        return promptTemplateLoader.load(DOCUMENT_GENERATION_PROMPT_RESOURCE);
    }

    private String normalizeMaterial(String material) {
        if (material == null) {
            return "";
        }
        return material
                .replace("\r", "")
                .replaceAll("\\n{3,}", "\n\n")
                .replaceAll("[ \\t]{2,}", " ")
                .trim();
    }

    private String truncate(String text, int maxLength) {
        if (text.length() <= maxLength) {
            return text;
        }
        int safeLength = Math.max(0, maxLength - 12);
        return text.substring(0, safeLength).trim() + "\n\n[内容已截断]";
    }

    private String defaultText(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }
}
