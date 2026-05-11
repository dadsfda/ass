package com.example.assistant.domain.rag;

import java.util.List;

public record RagSearchResult(
        List<String> chunks,
        List<RagSource> sources
) {
}
