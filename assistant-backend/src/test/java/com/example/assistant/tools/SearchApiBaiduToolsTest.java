package com.example.assistant.tools;

import com.example.assistant.config.SearchApiProperties;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class SearchApiBaiduToolsTest {

    @Test
    void shouldFormatOrganicSearchResults() {
        SearchApiProperties properties = new SearchApiProperties();
        properties.setDefaultPage(1);
        properties.setDefaultNum(10);

        SearchApiBaiduTools tool = new SearchApiBaiduTools(properties, request -> Map.of(
                "search_parameters", Map.of(
                        "q", request.query(),
                        "page", request.page(),
                        "num", request.num()
                ),
                "organic_results", List.of(
                        Map.of(
                                "position", 1,
                                "title", "Spring AI 教程",
                                "link", "https://example.com/spring-ai",
                                "snippet", "介绍 Spring AI 的基础用法"
                        )
                )
        ));

        String result = tool.searchWeb("Spring AI", null, null, null, null);

        assertThat(result).contains("Query: Spring AI");
        assertThat(result).contains("1. Spring AI 教程");
        assertThat(result).contains("Link: https://example.com/spring-ai");
    }
}
