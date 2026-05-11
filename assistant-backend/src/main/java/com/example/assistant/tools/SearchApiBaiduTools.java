package com.example.assistant.tools;

import com.example.assistant.config.SearchApiProperties;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
public class SearchApiBaiduTools {

    private final SearchApiProperties properties;
    private final SearchApiResponseExecutor responseExecutor;

    @Autowired
    public SearchApiBaiduTools(SearchApiProperties properties) {
        this(properties, buildDefaultExecutor(properties));
    }

    SearchApiBaiduTools(SearchApiProperties properties, SearchApiResponseExecutor responseExecutor) {
        this.properties = properties;
        this.responseExecutor = responseExecutor;
    }

    @Tool(description = "通过 SearchApi 调用百度搜索网页信息，适合查询中文互联网的实时内容。")
    public String searchWeb(String query, Integer page, Integer num, String ct, String gpc) {
        if (query == null || query.isBlank()) {
            throw new IllegalArgumentException("Search query must not be blank");
        }

        int resolvedPage = page != null ? page : properties.getDefaultPage();
        int resolvedNum = num != null ? num : properties.getDefaultNum();
        SearchApiBaiduRequest request = new SearchApiBaiduRequest(query.trim(), resolvedPage, resolvedNum, ct, gpc);
        Map<String, Object> response = responseExecutor.execute(request);
        return formatResponse(response, request);
    }

    private static SearchApiResponseExecutor buildDefaultExecutor(SearchApiProperties properties) {
        RestClient restClient = RestClient.builder()
                .baseUrl(properties.getBaseUrl())
                .build();

        return request -> {
            String apiKey = properties.getApiKey();
            if (apiKey == null || apiKey.isBlank()) {
                throw new IllegalStateException("Missing SearchApi API key. Please set searchapi.api-key.");
            }

            Map<String, Object> body = restClient.get()
                    .uri(uriBuilder -> {
                        uriBuilder.path("/api/v1/search")
                                .queryParam("engine", "baidu")
                                .queryParam("q", request.query())
                                .queryParam("page", request.page())
                                .queryParam("num", request.num())
                                .queryParam("api_key", apiKey);
                        if (request.ct() != null && !request.ct().isBlank()) {
                            uriBuilder.queryParam("ct", request.ct());
                        }
                        if (request.gpc() != null && !request.gpc().isBlank()) {
                            uriBuilder.queryParam("gpc", request.gpc());
                        }
                        return uriBuilder.build();
                    })
                    .retrieve()
                    .body(new ParameterizedTypeReference<Map<String, Object>>() {
                    });

            return body != null ? body : Map.of();
        };
    }

    private String formatResponse(Map<String, Object> response, SearchApiBaiduRequest request) {
        StringBuilder builder = new StringBuilder();
        Map<String, Object> searchParameters = getMap(response, "search_parameters");

        builder.append("Query: ").append(getString(searchParameters, "q", request.query())).append('\n');
        builder.append("Page: ").append(getValue(searchParameters, "page", request.page())).append('\n');
        builder.append("Number of results requested: ").append(getValue(searchParameters, "num", request.num())).append('\n');

        if (request.ct() != null && !request.ct().isBlank()) {
            builder.append("ct: ").append(request.ct()).append('\n');
        }
        if (request.gpc() != null && !request.gpc().isBlank()) {
            builder.append("gpc: ").append(request.gpc()).append('\n');
        }

        Map<String, Object> answerBox = getMap(response, "answer_box");
        if (!answerBox.isEmpty()) {
            builder.append('\n').append("Answer Box:").append('\n');
            for (Map.Entry<String, Object> entry : answerBox.entrySet()) {
                if (entry.getValue() != null) {
                    builder.append(entry.getKey()).append(": ").append(entry.getValue()).append('\n');
                }
            }
        }

        List<Map<String, Object>> organicResults = getListOfMaps(response, "organic_results");
        builder.append('\n').append("Organic Results:").append('\n');
        if (organicResults.isEmpty()) {
            builder.append("No organic results returned.");
            return builder.toString();
        }

        for (int i = 0; i < organicResults.size(); i++) {
            Map<String, Object> result = organicResults.get(i);
            Object position = result.getOrDefault("position", i + 1);
            builder.append(position).append(". ").append(getString(result, "title", "Untitled")).append('\n');
            appendField(builder, "Link", result.get("link"));
            appendField(builder, "Snippet", result.get("snippet"));
        }

        return builder.toString();
    }

    private void appendField(StringBuilder builder, String label, Object value) {
        if (value != null && !value.toString().isBlank()) {
            builder.append(label).append(": ").append(value).append('\n');
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> getMap(Map<String, Object> source, String key) {
        Object value = source.get(key);
        if (value instanceof Map<?, ?> mapValue) {
            return (Map<String, Object>) mapValue;
        }
        return Map.of();
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> getListOfMaps(Map<String, Object> source, String key) {
        Object value = source.get(key);
        if (!(value instanceof List<?> listValue)) {
            return List.of();
        }

        List<Map<String, Object>> results = new ArrayList<>();
        for (Object item : listValue) {
            if (item instanceof Map<?, ?> mapValue) {
                results.add((Map<String, Object>) mapValue);
            }
        }
        return results;
    }

    private String getString(Map<String, Object> source, String key, String defaultValue) {
        Object value = source.get(key);
        return value != null ? value.toString() : defaultValue;
    }

    private Object getValue(Map<String, Object> source, String key, Object defaultValue) {
        Object value = source.get(key);
        return value != null ? value : defaultValue;
    }

    record SearchApiBaiduRequest(String query, int page, int num, String ct, String gpc) {
    }

    @FunctionalInterface
    interface SearchApiResponseExecutor {
        Map<String, Object> execute(SearchApiBaiduRequest request);
    }
}
