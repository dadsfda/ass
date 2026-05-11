package com.example.assistant.tools;

import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AssistantToolRegistry {

    @Bean
    public ToolCallback[] assistantToolCallbacks(DateTimeTools dateTimeTools,
                                                 WebFetchTools webFetchTools,
                                                 SearchApiBaiduTools searchApiBaiduTools,
                                                 PdfGenerateTools pdfGenerateTools) {
        return ToolCallbacks.from(dateTimeTools, webFetchTools, searchApiBaiduTools, pdfGenerateTools);
    }
}
