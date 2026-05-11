package com.example.assistant.api;

import com.example.assistant.application.ChatHistoryService;
import com.example.assistant.domain.chat.ChatSessionSummary;
import com.example.assistant.domain.chat.PersistedChatMessage;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/chat/sessions")
public class ChatSessionController {

    private final ChatHistoryService chatHistoryService;

    public ChatSessionController(ChatHistoryService chatHistoryService) {
        this.chatHistoryService = chatHistoryService;
    }

    @GetMapping
    public List<ChatSessionSummary> listSessions() {
        return chatHistoryService.listSessions();
    }

    @GetMapping("/{sessionId}/messages")
    public List<PersistedChatMessage> listMessages(@PathVariable String sessionId) {
        return chatHistoryService.listMessages(sessionId);
    }

    @DeleteMapping("/{sessionId}")
    public void deleteSession(@PathVariable String sessionId) {
        chatHistoryService.deleteSession(sessionId);
    }
}
