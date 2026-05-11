package com.example.assistant.config;

import org.springframework.ai.document.Document;
import org.springframework.ai.reader.TextReader;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class VectorStoreConfig {

    @Bean
    @ConditionalOnBean(VectorStore.class)
    public CommandLineRunner seedKnowledgeBase(VectorStore vectorStore) {
        return args -> {
            TextReader textReader = new TextReader("classpath:demo-knowledge-base.txt");
            List<Document> documents = new TokenTextSplitter().transform(textReader.read());
            if (!documents.isEmpty()) {
                vectorStore.add(documents);
            }
        };
    }
}
