package com.example.assistant.application;

import com.example.assistant.domain.rag.IndexedDocument;
import com.example.assistant.domain.rag.RagDocumentRepository;
import com.example.assistant.domain.rag.RagSearchResult;
import com.example.assistant.domain.rag.RagSource;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class RagService {

    private static final int DEFAULT_TOP_K = 4;

    private final VectorStore vectorStore;
    private final TokenTextSplitter tokenTextSplitter;
    private final RagDocumentRepository ragDocumentRepository;

    @Autowired
    public RagService(VectorStore vectorStore, RagDocumentRepository ragDocumentRepository) {
        this(vectorStore, new TokenTextSplitter(), ragDocumentRepository);
    }

    public RagService(VectorStore vectorStore) {
        this(vectorStore, new TokenTextSplitter(), new NoopRagDocumentRepository());
    }

    RagService(VectorStore vectorStore, TokenTextSplitter tokenTextSplitter) {
        this(vectorStore, tokenTextSplitter, new NoopRagDocumentRepository());
    }

    RagService(VectorStore vectorStore,
               TokenTextSplitter tokenTextSplitter,
               RagDocumentRepository ragDocumentRepository) {
        this.vectorStore = vectorStore;
        this.tokenTextSplitter = tokenTextSplitter;
        this.ragDocumentRepository = ragDocumentRepository;
    }

    public IndexedDocument indexText(String fileName, String content) {
        String normalizedFileName = normalizeFileName(fileName);
        String fileType = resolveFileType(normalizedFileName);
        if (!"txt".equals(fileType) && !"md".equals(fileType)) {
            throw new IllegalArgumentException("仅支持 .txt 和 .md 文档上传");
        }
        if (content == null || content.isBlank()) {
            throw new IllegalArgumentException("文档内容不能为空");
        }

        String documentId = UUID.randomUUID().toString();
        List<Document> rawDocuments = List.of(new Document(
                normalizeContent(content),
                Map.of(
                        "documentId", documentId,
                        "fileName", normalizedFileName,
                        "fileType", fileType,
                        "sourceType", "upload"
                )
        ));
        List<Document> chunks = tokenTextSplitter.transform(rawDocuments);
        List<Document> indexedChunks = addChunkMetadata(chunks, documentId, normalizedFileName, fileType);
        vectorStore.add(indexedChunks);
        IndexedDocument indexedDocument = new IndexedDocument(documentId, normalizedFileName, fileType, indexedChunks.size(), "indexed");
        ragDocumentRepository.save(indexedDocument);
        return indexedDocument;
    }

    public RagSearchResult search(String query, int topK) {
        if (query == null || query.isBlank()) {
            throw new IllegalArgumentException("检索问题不能为空");
        }
        int resolvedTopK = topK > 0 ? topK : DEFAULT_TOP_K;
        List<Document> documents = vectorStore.similaritySearch(SearchRequest.builder()
                .query(query.trim())
                .topK(resolvedTopK)
                .build());
        return new RagSearchResult(
                documents.stream().map(Document::getText).toList(),
                documents.stream().map(this::toSource).toList()
        );
    }

    public void deleteDocument(String documentId) {
        String normalizedDocumentId = normalizeDocumentId(documentId);
        FilterExpressionBuilder builder = new FilterExpressionBuilder();
        vectorStore.delete(builder.and(
                builder.eq("documentId", normalizedDocumentId),
                builder.eq("sourceType", "upload")
        ).build());
        ragDocumentRepository.deleteByDocumentId(normalizedDocumentId);
    }

    public List<IndexedDocument> listDocuments() {
        return ragDocumentRepository.findAll();
    }

    private List<Document> addChunkMetadata(List<Document> chunks,
                                            String documentId,
                                            String fileName,
                                            String fileType) {
        java.util.ArrayList<Document> indexedChunks = new java.util.ArrayList<>();
        for (int index = 0; index < chunks.size(); index++) {
            Document chunk = chunks.get(index);
            indexedChunks.add(new Document(
                    chunk.getText(),
                    Map.of(
                            "documentId", documentId,
                            "fileName", fileName,
                            "fileType", fileType,
                            "sourceType", "upload",
                            "chunkIndex", index
                    )
            ));
        }
        return indexedChunks;
    }

    private RagSource toSource(Document document) {
        Map<String, Object> metadata = document.getMetadata();
        return new RagSource(
                asString(metadata.get("documentId")),
                asString(metadata.get("fileName")),
                asInt(metadata.get("chunkIndex")),
                snippet(document.getText())
        );
    }

    private String normalizeFileName(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            throw new IllegalArgumentException("文件名不能为空");
        }
        return fileName.trim();
    }

    private String normalizeDocumentId(String documentId) {
        if (documentId == null || documentId.isBlank()) {
            throw new IllegalArgumentException("文档 ID 不能为空");
        }
        return documentId.trim();
    }

    private String resolveFileType(String fileName) {
        int dotIndex = fileName.lastIndexOf('.');
        if (dotIndex < 0 || dotIndex == fileName.length() - 1) {
            return "";
        }
        return fileName.substring(dotIndex + 1).toLowerCase(Locale.ROOT);
    }

    private String normalizeContent(String content) {
        return content
                .replace("\r", "")
                .replaceAll("\\n{3,}", "\n\n")
                .trim();
    }

    private String asString(Object value) {
        return value == null ? "" : value.toString();
    }

    private int asInt(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value == null) {
            return 0;
        }
        return Integer.parseInt(value.toString());
    }

    private String snippet(String text) {
        if (text == null) {
            return "";
        }
        String normalized = text.replaceAll("\\s+", " ").trim();
        if (normalized.length() <= 120) {
            return normalized;
        }
        return normalized.substring(0, 120).trim();
    }

    private static class NoopRagDocumentRepository implements RagDocumentRepository {

        @Override
        public void save(IndexedDocument document) {
        }

        @Override
        public List<IndexedDocument> findAll() {
            return List.of();
        }

        @Override
        public void deleteByDocumentId(String documentId) {
        }
    }
}
