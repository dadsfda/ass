package com.example.assistant;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import com.example.assistant.advisor.MyLoggerAdvisor;
import com.example.assistant.domain.rag.RagDocumentRepository;
import com.example.assistant.domain.chat.ChatHistoryRepository;

@SpringBootTest(properties = {
        "spring.ai.dashscope.enabled=false",
        "spring.ai.dashscope.api-key=test-api-key",
        "spring.autoconfigure.exclude=org.springframework.ai.vectorstore.pinecone.autoconfigure.PineconeVectorStoreAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.jdbc.JdbcTemplateAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.sql.init.SqlInitializationAutoConfiguration"
})
@Import(AssistantBackendApplicationTests.TestBeans.class)
class AssistantBackendApplicationTests {

    @MockBean
    private ChatClient chatClient;

    @MockBean
    private MessageChatMemoryAdvisor messageChatMemoryAdvisor;

    @MockBean
    private MyLoggerAdvisor myLoggerAdvisor;

    @MockBean
    private VectorStore vectorStore;

    @MockBean
    private RagDocumentRepository ragDocumentRepository;

    @MockBean
    private ChatHistoryRepository chatHistoryRepository;

    @Test
    void contextLoads() {
    }

    @TestConfiguration
    static class TestBeans {

        @Bean
        ToolCallback[] toolCallbacks() {
            return new ToolCallback[0];
        }
    }
}
