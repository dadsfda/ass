package com.example.assistant.api;

import com.example.assistant.application.RagService;
import com.example.assistant.domain.rag.IndexedDocument;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(RagDocumentController.class)
class RagDocumentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private RagService ragService;

    @Test
    void shouldUploadTextDocumentIntoGlobalKnowledgeBase() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "assistant.md",
                MediaType.TEXT_MARKDOWN_VALUE,
                "# 智能秘书".getBytes(StandardCharsets.UTF_8)
        );
        when(ragService.indexText("assistant.md", "# 智能秘书"))
                .thenReturn(new IndexedDocument("doc-1", "assistant.md", "md", 1, "indexed"));

        mockMvc.perform(multipart("/api/rag/documents").file(file))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documentId").value("doc-1"))
                .andExpect(jsonPath("$.fileName").value("assistant.md"))
                .andExpect(jsonPath("$.status").value("indexed"));
    }

    @Test
    void shouldDeleteUploadedDocumentByDocumentId() throws Exception {
        mockMvc.perform(delete("/api/rag/documents/doc-1"))
                .andExpect(status().isNoContent());

        verify(ragService).deleteDocument("doc-1");
    }

    @Test
    void shouldListPersistedUploadedDocuments() throws Exception {
        when(ragService.listDocuments())
                .thenReturn(List.of(new IndexedDocument("doc-1", "assistant.md", "md", 2, "indexed")));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/rag/documents"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].documentId").value("doc-1"))
                .andExpect(jsonPath("$[0].fileName").value("assistant.md"))
                .andExpect(jsonPath("$[0].chunkCount").value(2));
    }
}
