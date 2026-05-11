package com.example.assistant.advisor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClientMessageAggregator;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.util.List;

@Component
public class MyLoggerAdvisor implements CallAdvisor, StreamAdvisor {

    private static final Logger log = LoggerFactory.getLogger(MyLoggerAdvisor.class);

    @Override
    public String getName() {
        return this.getClass().getSimpleName();
    }

    @Override
    public int getOrder() {
        return 0;
    }

    private ChatClientRequest before(ChatClientRequest request) {
        String userText = request.prompt() != null && request.prompt().getUserMessage() != null
                ? request.prompt().getUserMessage().getText()
                : request.prompt() != null ? request.prompt().getContents() : "";
        log.info("AI Request: {}", userText);
        return request;
    }

    private void observeAfter(ChatClientResponse response) {
        AssistantMessage output = response != null && response.chatResponse() != null
                && response.chatResponse().getResult() != null
                ? response.chatResponse().getResult().getOutput()
                : null;
        String text = output != null ? output.getText() : "";
        logToolCalls(output);
        log.info("AI Response: {}", text);
    }

    private void logToolCalls(AssistantMessage output) {
        if (output == null) {
            return;
        }
        List<AssistantMessage.ToolCall> toolCalls = output.getToolCalls();
        if (toolCalls == null || toolCalls.isEmpty()) {
            return;
        }
        for (AssistantMessage.ToolCall toolCall : toolCalls) {
            log.info("AI Tool Call: name={}, arguments={}", toolCall.name(), toolCall.arguments());
        }
    }

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        ChatClientRequest advisedRequest = before(request);
        ChatClientResponse response = chain.nextCall(advisedRequest);
        observeAfter(response);
        return response;
    }

    @Override
    public Flux<ChatClientResponse> adviseStream(ChatClientRequest request, StreamAdvisorChain chain) {
        ChatClientRequest advisedRequest = before(request);
        Flux<ChatClientResponse> responses = chain.nextStream(advisedRequest);
        return new ChatClientMessageAggregator().aggregateChatClientResponse(responses, this::observeAfter);
    }
}
