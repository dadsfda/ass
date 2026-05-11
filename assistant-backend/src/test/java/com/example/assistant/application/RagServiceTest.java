package com.example.assistant.application;

import com.example.assistant.domain.rag.IndexedDocument;
import com.example.assistant.domain.rag.RagDocumentRepository;
import com.example.assistant.domain.rag.RagSearchResult;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RagServiceTest {

    @Test
    void shouldIndexMarkdownDocumentWithSourceMetadata() {
        VectorStore vectorStore = mock(VectorStore.class);
        RagService service = new RagService(vectorStore);

        IndexedDocument indexedDocument = service.indexText(
                "assistant.md",
                "# 智能秘书\n\n这是项目说明。"
        );

        assertThat(indexedDocument.fileName()).isEqualTo("assistant.md");
        assertThat(indexedDocument.status()).isEqualTo("indexed");
        assertThat(indexedDocument.chunkCount()).isGreaterThan(0);

        ArgumentCaptor<List<Document>> captor = ArgumentCaptor.forClass(List.class);
        verify(vectorStore).add(captor.capture());
        Document firstChunk = captor.getValue().get(0);
        assertThat(firstChunk.getMetadata())
                .containsEntry("documentId", indexedDocument.documentId())
                .containsEntry("fileName", "assistant.md")
                .containsEntry("sourceType", "upload")
                .containsKey("chunkIndex");
    }

    @Test
    void shouldRejectUnsupportedDocumentExtension() {
        RagService service = new RagService(mock(VectorStore.class));

        assertThatThrownBy(() -> service.indexText("report.pdf", "PDF text"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("仅支持 .txt 和 .md");
    }

    @Test
    void shouldSearchGlobalKnowledgeAndReturnSources() {
        VectorStore vectorStore = mock(VectorStore.class);
        Document chunk = new Document(
                "智能秘书支持 RAG 问答",
                Map.of(
                        "documentId", "doc-1",
                        "fileName", "assistant.md",
                        "chunkIndex", 0,
                        "sourceType", "upload"
                )
        );
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(chunk));
        RagService service = new RagService(vectorStore);

        RagSearchResult result = service.search("智能秘书支持什么能力", 3);

        assertThat(result.chunks()).hasSize(1);
        assertThat(result.sources()).hasSize(1);
        assertThat(result.sources().get(0).fileName()).isEqualTo("assistant.md");
        assertThat(result.sources().get(0).chunkIndex()).isEqualTo(0);
    }

    @Test
    void shouldDeleteUploadedDocumentChunksByDocumentId() {
        VectorStore vectorStore = mock(VectorStore.class);
        RagDocumentRepository documentRepository = mock(RagDocumentRepository.class);
        RagService service = new RagService(vectorStore, documentRepository);

        service.deleteDocument("doc-1");

        ArgumentCaptor<Filter.Expression> captor = ArgumentCaptor.forClass(Filter.Expression.class);
        verify(vectorStore).delete(captor.capture());
        verify(documentRepository).deleteByDocumentId("doc-1");
        assertThat(captor.getValue().toString()).contains("documentId", "doc-1");
    }

    @Test
    void shouldRejectBlankDocumentIdWhenDeleting() {
        RagService service = new RagService(mock(VectorStore.class));

        assertThatThrownBy(() -> service.deleteDocument(" "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("文档 ID 不能为空");
    }

    @Test
    void shouldPersistUploadedDocumentMetadata() {
        VectorStore vectorStore = mock(VectorStore.class);
        RagDocumentRepository documentRepository = mock(RagDocumentRepository.class);
        RagService service = new RagService(vectorStore, documentRepository);

        IndexedDocument document = service.indexText("assistant.md", "# 智能秘书");

        verify(documentRepository).save(document);
    }

    @Test
    void shouldListPersistedUploadedDocuments() {
        RagDocumentRepository documentRepository = mock(RagDocumentRepository.class);
        RagService service = new RagService(mock(VectorStore.class), documentRepository);
        IndexedDocument document = new IndexedDocument("doc-1", "assistant.md", "md", 2, "indexed");
        when(documentRepository.findAll()).thenReturn(List.of(document));

        List<IndexedDocument> documents = service.listDocuments();

        assertThat(documents).containsExactly(document);
    }
}
