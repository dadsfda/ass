package com.example.assistant.domain.rag;

public record RagSource(
        String documentId,
        String fileName,
        int chunkIndex,
        String snippet
) {
}
