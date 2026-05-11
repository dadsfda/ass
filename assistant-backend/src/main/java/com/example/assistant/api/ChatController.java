package com.example.assistant.api;

import com.example.assistant.application.AssistantOrchestratorService;
import com.example.assistant.application.ChatApplicationService;
import com.example.assistant.application.ChatHistoryService;
import com.example.assistant.application.RagChatApplicationService;
import com.example.assistant.application.TaskExecutionApplicationService;
import com.example.assistant.application.TaskPlanningApplicationService;
import com.example.assistant.application.ToolChatApplicationService;
import com.example.assistant.domain.chat.ChatRequest;
import com.example.assistant.domain.chat.ChatResponse;
import com.example.assistant.domain.chat.ChatStreamChunk;
import com.example.assistant.domain.chat.ChatStreamEvent;
import com.example.assistant.domain.chat.RagChatRequest;
import com.example.assistant.domain.chat.TaskExecutionResponse;
import com.example.assistant.domain.chat.TaskExecutionStreamEvent;
import com.example.assistant.domain.chat.TaskPlanResponse;
import com.example.assistant.domain.chat.ToolChatRequest;
import com.example.assistant.domain.rag.RagSource;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private final ChatApplicationService chatApplicationService;
    private final RagChatApplicationService ragChatApplicationService;
    private final ToolChatApplicationService toolChatApplicationService;
    private final TaskPlanningApplicationService taskPlanningApplicationService;
    private final TaskExecutionApplicationService taskExecutionApplicationService;
    private final AssistantOrchestratorService assistantOrchestratorService;
    private final ChatHistoryService chatHistoryService;

    public ChatController(ChatApplicationService chatApplicationService,
                          RagChatApplicationService ragChatApplicationService,
                          ToolChatApplicationService toolChatApplicationService,
                          TaskPlanningApplicationService taskPlanningApplicationService,
                          TaskExecutionApplicationService taskExecutionApplicationService,
                          AssistantOrchestratorService assistantOrchestratorService,
                          ChatHistoryService chatHistoryService) {
        this.chatApplicationService = chatApplicationService;
        this.ragChatApplicationService = ragChatApplicationService;
        this.toolChatApplicationService = toolChatApplicationService;
        this.taskPlanningApplicationService = taskPlanningApplicationService;
        this.taskExecutionApplicationService = taskExecutionApplicationService;
        this.assistantOrchestratorService = assistantOrchestratorService;
        this.chatHistoryService = chatHistoryService;
    }

    @PostMapping
    public ChatResponse chat(@Valid @RequestBody ChatRequest request) {
        ChatResponse response = chatApplicationService.chat(request.message(), request.conversationId());
        persistExchange(request.message(), response);
        return response;
    }

    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<ChatStreamEvent>> chatStream(@Valid @RequestBody ChatRequest request) {
        return toEventStream(chatApplicationService.streamChat(request.message(), request.conversationId()), request.message());
    }

    @PostMapping("/rag")
    public ChatResponse ragChat(@Valid @RequestBody RagChatRequest request) {
        ChatResponse response = ragChatApplicationService.chat(request.message(), request.conversationId());
        persistExchange(request.message(), response);
        return response;
    }

    @PostMapping(value = "/rag/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<ChatStreamEvent>> ragChatStream(@Valid @RequestBody RagChatRequest request) {
        return toEventStream(ragChatApplicationService.streamChat(request.message(), request.conversationId()), request.message());
    }

    @PostMapping("/tool")
    public ChatResponse toolChat(@Valid @RequestBody ToolChatRequest request) {
        ChatResponse response = toolChatApplicationService.chat(request.message(), request.conversationId());
        persistExchange(request.message(), response);
        return response;
    }

    @PostMapping(value = "/tool/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<ChatStreamEvent>> toolChatStream(@Valid @RequestBody ToolChatRequest request) {
        return toEventStream(toolChatApplicationService.streamChat(request.message(), request.conversationId()), request.message());
    }

    @PostMapping("/task-plan")
    public TaskPlanResponse taskPlan(@Valid @RequestBody ChatRequest request) {
        return taskPlanningApplicationService.plan(request.message(), request.conversationId());
    }

    @PostMapping("/task-execute")
    public TaskExecutionResponse taskExecute(@Valid @RequestBody ChatRequest request) {
        return taskExecutionApplicationService.execute(request.message(), request.conversationId());
    }

    @PostMapping(value = "/task-execute/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<TaskExecutionStreamEvent>> taskExecuteStream(
            @Valid @RequestBody ChatRequest request
    ) {
        return taskExecutionApplicationService.streamExecute(request.message(), request.conversationId())
                .map(event -> ServerSentEvent.<TaskExecutionStreamEvent>builder()
                        .event(event.kind())
                        .data(event)
                        .build())
                .onErrorResume(error -> Flux.just(
                        ServerSentEvent.<TaskExecutionStreamEvent>builder()
                                .event("error")
                                .data(TaskExecutionStreamEvent.status(
                                        "task",
                                        "任务执行",
                                        "failed",
                                        error.getMessage(),
                                        null,
                                        null
                                ))
                                .build()
                ));
    }

    @PostMapping("/dispatch")
    public ChatResponse dispatchChat(@Valid @RequestBody ChatRequest request) {
        ChatResponse response = assistantOrchestratorService.chat(request.message(), request.conversationId());
        persistExchange(request.message(), response);
        return response;
    }

    @PostMapping(value = "/dispatch/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<ChatStreamEvent>> dispatchChatStream(@Valid @RequestBody ChatRequest request) {
        return toEventStream(assistantOrchestratorService.streamChat(request.message(), request.conversationId()), request.message());
    }

    private Flux<ServerSentEvent<ChatStreamEvent>> toEventStream(ChatStreamChunk streamChunk) {
        return toEventStream(streamChunk, null);
    }

    private Flux<ServerSentEvent<ChatStreamEvent>> toEventStream(ChatStreamChunk streamChunk, String userMessage) {
        if (userMessage != null && !userMessage.isBlank()) {
            chatHistoryService.recordUserMessage(streamChunk.conversationId(), userMessage);
        }
        StringBuilder assistantContent = new StringBuilder();
        List<RagSource> assistantSources = new ArrayList<>();
        Flux<ServerSentEvent<ChatStreamEvent>> deltaStream = streamChunk.chunks()
                .doOnNext(event -> {
                    appendAssistantContent(assistantContent, event);
                    appendAssistantSources(assistantSources, event);
                })
                .doOnComplete(() -> chatHistoryService.recordAssistantMessage(
                        streamChunk.conversationId(),
                        assistantContent.toString(),
                        assistantSources
                ))
                .map(event -> ServerSentEvent.<ChatStreamEvent>builder()
                        .event(event.kind())
                        .data(event)
                        .build());

        Flux<ServerSentEvent<ChatStreamEvent>> doneStream = Flux.just(
                ServerSentEvent.<ChatStreamEvent>builder()
                        .event("done")
                        .data(ChatStreamEvent.done(streamChunk.conversationId()))
                        .build()
        );

        return deltaStream
                .concatWith(doneStream)
                .onErrorResume(error -> Flux.just(
                        ServerSentEvent.<ChatStreamEvent>builder()
                                .event("error")
                                .data(ChatStreamEvent.error(error.getMessage()))
                                .build()
                ));
    }

    private void persistExchange(String userMessage, ChatResponse response) {
        chatHistoryService.recordUserMessage(response.conversationId(), userMessage);
        chatHistoryService.recordAssistantMessage(response.conversationId(), response.content(), response.sources());
    }

    private void appendAssistantContent(StringBuilder assistantContent, ChatStreamEvent event) {
        if (event == null || event.content() == null || event.content().isBlank()) {
            return;
        }
        if ("delta".equals(event.kind()) || "plan".equals(event.kind()) || "document".equals(event.kind())) {
            assistantContent.append(event.content());
        }
    }

    private void appendAssistantSources(List<RagSource> assistantSources, ChatStreamEvent event) {
        if (event == null || event.sources() == null || event.sources().isEmpty()) {
            return;
        }
        assistantSources.addAll(event.sources());
    }
}
