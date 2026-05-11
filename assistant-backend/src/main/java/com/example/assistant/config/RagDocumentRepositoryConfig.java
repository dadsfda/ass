package com.example.assistant.config;

import com.example.assistant.domain.rag.IndexedDocument;
import com.example.assistant.domain.rag.RagDocumentRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class RagDocumentRepositoryConfig {

    @Bean
    @ConditionalOnMissingBean(RagDocumentRepository.class)
    public RagDocumentRepository noopRagDocumentRepository() {
        return new RagDocumentRepository() {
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
        };
    }
}
