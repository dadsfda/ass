package com.example.assistant.tools;

import com.example.assistant.config.SearchApiProperties;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;

import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class AssistantToolRegistryTest {

    @Test
    void shouldRegisterPdfToolTogetherWithExistingTools() {
        AssistantToolRegistry registry = new AssistantToolRegistry();
        SearchApiProperties properties = new SearchApiProperties();
        SearchApiBaiduTools searchTool = new SearchApiBaiduTools(properties, request -> Map.of());
        PdfGenerateTools pdfGenerateTools = new PdfGenerateTools(Path.of("generated", "test-pdfs"), (html, output) -> output);

        ToolCallback[] callbacks = registry.assistantToolCallbacks(
                new DateTimeTools(),
                new WebFetchTools(),
                searchTool,
                pdfGenerateTools
        );

        assertThat(callbacks).hasSize(4);
    }
}
