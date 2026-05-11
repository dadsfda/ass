package com.example.assistant.infrastructure.rag;

import com.example.assistant.domain.rag.IndexedDocument;
import com.example.assistant.domain.rag.RagDocumentRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public class JdbcRagDocumentRepository implements RagDocumentRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcRagDocumentRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void save(IndexedDocument document) {
        jdbcTemplate.update("""
                        INSERT INTO rag_documents (document_id, file_name, file_type, chunk_count, status, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, NOW(), NOW())
                        ON DUPLICATE KEY UPDATE
                            file_name = VALUES(file_name),
                            file_type = VALUES(file_type),
                            chunk_count = VALUES(chunk_count),
                            status = VALUES(status),
                            updated_at = NOW()
                        """,
                document.documentId(),
                document.fileName(),
                document.fileType(),
                document.chunkCount(),
                document.status()
        );
    }

    @Override
    public List<IndexedDocument> findAll() {
        return jdbcTemplate.query("""
                        SELECT document_id, file_name, file_type, chunk_count, status
                        FROM rag_documents
                        ORDER BY updated_at DESC
                        """,
                (rs, rowNum) -> new IndexedDocument(
                        rs.getString("document_id"),
                        rs.getString("file_name"),
                        rs.getString("file_type"),
                        rs.getInt("chunk_count"),
                        rs.getString("status")
                )
        );
    }

    @Override
    public void deleteByDocumentId(String documentId) {
        jdbcTemplate.update("DELETE FROM rag_documents WHERE document_id = ?", documentId);
    }
}
