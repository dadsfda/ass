package com.example.assistant.domain.rag;

import java.util.List;

public interface RagDocumentRepository {

    void save(IndexedDocument document);

    List<IndexedDocument> findAll();

    void deleteByDocumentId(String documentId);
}
