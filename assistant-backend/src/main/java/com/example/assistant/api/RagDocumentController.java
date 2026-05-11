package com.example.assistant.api;

import com.example.assistant.application.RagService;
import com.example.assistant.domain.rag.IndexedDocument;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/rag/documents")
public class RagDocumentController {

    private final RagService ragService;

    public RagDocumentController(RagService ragService) {
        this.ragService = ragService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public IndexedDocument upload(@RequestPart("file") MultipartFile file) throws IOException {
        String content = new String(file.getBytes(), StandardCharsets.UTF_8);
        return ragService.indexText(file.getOriginalFilename(), content);
    }

    @GetMapping
    public List<IndexedDocument> list() {
        return ragService.listDocuments();
    }

    @DeleteMapping("/{documentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String documentId) {
        ragService.deleteDocument(documentId);
    }
}
