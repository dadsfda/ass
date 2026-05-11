package com.example.assistant.api;

import com.example.assistant.application.ChatHistoryService;
import com.example.assistant.domain.chat.ChatSessionSummary;
import com.example.assistant.domain.chat.PersistedChatMessage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ChatSessionController.class)
class ChatSessionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ChatHistoryService chatHistoryService;

    @Test
    void shouldListSessions() throws Exception {
        LocalDateTime now = LocalDateTime.of(2026, 5, 3, 22, 0);
        when(chatHistoryService.listSessions()).thenReturn(List.of(
                new ChatSessionSummary("s1", "会议纪要", "active", now, now, now)
        ));

        mockMvc.perform(get("/api/chat/sessions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("s1"))
                .andExpect(jsonPath("$[0].title").value("会议纪要"));
    }

    @Test
    void shouldListSessionMessages() throws Exception {
        LocalDateTime now = LocalDateTime.of(2026, 5, 3, 22, 0);
        when(chatHistoryService.listMessages("s1")).thenReturn(List.of(
                new PersistedChatMessage(1L, "s1", "user", "你好", "{}", now),
                new PersistedChatMessage(2L, "s1", "assistant", "你好，我在", "{}", now)
        ));

        mockMvc.perform(get("/api/chat/sessions/s1/messages"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].role").value("user"))
                .andExpect(jsonPath("$[1].content").value("你好，我在"));
    }

    @Test
    void shouldDeleteSession() throws Exception {
        mockMvc.perform(delete("/api/chat/sessions/s1"))
                .andExpect(status().isOk());

        verify(chatHistoryService).deleteSession("s1");
    }
}
