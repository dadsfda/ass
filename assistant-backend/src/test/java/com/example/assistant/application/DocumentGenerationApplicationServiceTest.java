package com.example.assistant.application;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DocumentGenerationApplicationServiceTest {

    @Test
    void shouldGenerateStructuredDocumentFromExecutionOutputs() {
        ChatClient chatClient = mock(ChatClient.class);
        ChatClient.ChatClientRequestSpec requestSpec = mock(ChatClient.ChatClientRequestSpec.class);
        ChatClient.CallResponseSpec callResponseSpec = mock(ChatClient.CallResponseSpec.class);

        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.system(anyString())).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(callResponseSpec);
        when(callResponseSpec.content()).thenReturn("行业研究报告：\n1. 市场概览\n2. 竞品分析");

        DocumentGenerationApplicationService service = new DocumentGenerationApplicationService(chatClient);

        String document = service.generate(
                "行业研究",
                "完成智能秘书产品研究",
                List.of("找到3条竞品资料", "补充了知识库观点"),
                "REPORT",
                "doc-1");

        assertThat(document).contains("行业研究报告");
        assertThat(document).contains("竞品分析");
    }

    @Test
    void shouldCompactMaterialsBeforeSendingToModel() {
        DocumentGenerationApplicationService service = new DocumentGenerationApplicationService(mock(ChatClient.class));
        String longMaterial = "A".repeat(DocumentGenerationApplicationService.MAX_SINGLE_MATERIAL_LENGTH + 400);
        String secondMaterial = "B".repeat(DocumentGenerationApplicationService.MAX_SINGLE_MATERIAL_LENGTH);

        List<String> compacted = service.compactMaterials(List.of(longMaterial, secondMaterial));

        assertThat(compacted).hasSize(2);
        assertThat(compacted.get(0)).contains("[内容已截断]");
        assertThat(compacted.stream().mapToInt(String::length).sum())
                .isLessThanOrEqualTo(DocumentGenerationApplicationService.MAX_TOTAL_MATERIAL_LENGTH);
    }

    @Test
    void shouldBuildCompactUserPrompt() {
        DocumentGenerationApplicationService service = new DocumentGenerationApplicationService(mock(ChatClient.class));
        String prompt = service.buildUserPrompt(
                "行业研究",
                "完成智能秘书产品研究",
                List.of("第一段材料", "第二段材料"),
                "PDF",
                "doc-2");

        assertThat(prompt).contains("任务类型：行业研究");
        assertThat(prompt).contains("输出类型：PDF");
        assertThat(prompt).contains("1. 第一段材料");
        assertThat(prompt).contains("请直接输出最终文档正文");
    }
}
