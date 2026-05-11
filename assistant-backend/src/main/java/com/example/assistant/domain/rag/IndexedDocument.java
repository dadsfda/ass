package com.example.assistant.domain.rag;

public record IndexedDocument(
        String documentId,
        String fileName,
        String fileType,
        int chunkCount,
        String status
) {
}
