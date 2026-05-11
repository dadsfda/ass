package com.example.assistant.application;

import com.example.assistant.domain.chat.ChatResponse;
import com.example.assistant.domain.chat.ChatStreamChunk;
import com.example.assistant.domain.chat.ChatStreamEvent;
import com.example.assistant.domain.chat.TaskExecutionResponse;
import com.example.assistant.domain.chat.TaskExecutionStreamEvent;
import com.example.assistant.domain.chat.TaskPlanResponse;
import com.example.assistant.domain.rag.RagSource;
import com.example.assistant.infrastructure.memory.InMemoryChatMemoryRepository;
import com.example.assistant.infrastructure.prompt.PromptTemplateLoader;
import com.example.assistant.tools.PdfGenerateTools;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import reactor.core.publisher.Flux;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AssistantOrchestratorServiceTest {

    private final AssistantPromptPolicy assistantPromptPolicy =
            new AssistantPromptPolicy(new PromptTemplateLoader(new DefaultResourceLoader()));
    private final InMemoryChatMemoryRepository chatMemoryRepository = new InMemoryChatMemoryRepository();
    private final ConversationContextService conversationContextService =
            new ConversationContextService(chatMemoryRepository);

    @Test
    void shouldRouteRealtimeQuestionToToolAssistant() {
        StubAssistantScene generalAssistant = new StubAssistantScene(AssistantSceneType.GENERAL, "通用回复");
        StubAssistantScene ragAssistant = new StubAssistantScene(AssistantSceneType.RAG, "知识库回答");
        StubAssistantScene toolAssistant = new StubAssistantScene(AssistantSceneType.TOOL, "工具回复");
        StubTaskPlanningApplicationService taskPlanningApplicationService = new StubTaskPlanningApplicationService();
        TaskExecutionApplicationService taskExecutionApplicationService = new StubTaskExecutionApplicationService("任务执行结果");
        AssistantOrchestratorService service = new AssistantOrchestratorService(
                List.of(generalAssistant, ragAssistant, toolAssistant),
                assistantPromptPolicy,
                createDecisionMaker("simple_chat", AssistantSceneType.TOOL),
                conversationContextService,
                taskPlanningApplicationService,
                taskExecutionApplicationService);

        ChatResponse response = service.chat("今天北京天气怎么样", "m1");

        assertThat(response.conversationId()).isEqualTo("m1");
        assertThat(response.content()).isEqualTo("工具回复");
        assertThat(toolAssistant.lastSystemPrompt).contains("当前已选择场景：工具秘书");
    }

    @Test
    void shouldRouteKnowledgeQuestionToRagAssistant() {
        StubAssistantScene generalAssistant = new StubAssistantScene(AssistantSceneType.GENERAL, "通用回复");
        StubAssistantScene ragAssistant = new StubAssistantScene(AssistantSceneType.RAG, "知识库回答");
        StubAssistantScene toolAssistant = new StubAssistantScene(AssistantSceneType.TOOL, "工具回复");
        StubTaskPlanningApplicationService taskPlanningApplicationService = new StubTaskPlanningApplicationService();
        TaskExecutionApplicationService taskExecutionApplicationService = new StubTaskExecutionApplicationService("任务执行结果");
        AssistantOrchestratorService service = new AssistantOrchestratorService(
                List.of(generalAssistant, ragAssistant, toolAssistant),
                assistantPromptPolicy,
                createDecisionMaker("simple_chat", AssistantSceneType.RAG),
                conversationContextService,
                taskPlanningApplicationService,
                taskExecutionApplicationService);

        ChatResponse response = service.chat("根据知识库说明一下系统架构", "m2");

        assertThat(response.conversationId()).isEqualTo("m2");
        assertThat(response.content()).isEqualTo("知识库回答");
        assertThat(ragAssistant.lastSystemPrompt).contains("当前已选择场景：知识库秘书");
    }

    @Test
    void shouldFallbackToGeneralAssistant() {
        StubAssistantScene generalAssistant = new StubAssistantScene(AssistantSceneType.GENERAL, "通用回复");
        StubAssistantScene ragAssistant = new StubAssistantScene(AssistantSceneType.RAG, "知识库回答");
        StubAssistantScene toolAssistant = new StubAssistantScene(AssistantSceneType.TOOL, "工具回复");
        StubTaskPlanningApplicationService taskPlanningApplicationService = new StubTaskPlanningApplicationService();
        TaskExecutionApplicationService taskExecutionApplicationService = new StubTaskExecutionApplicationService("任务执行结果");
        AssistantOrchestratorService service = new AssistantOrchestratorService(
                List.of(generalAssistant, ragAssistant, toolAssistant),
                assistantPromptPolicy,
                createDecisionMaker("simple_chat", AssistantSceneType.GENERAL),
                conversationContextService,
                taskPlanningApplicationService,
                taskExecutionApplicationService);

        ChatResponse response = service.chat("帮我润色这段项目介绍", "m3");

        assertThat(response.conversationId()).isEqualTo("m3");
        assertThat(response.content()).isEqualTo("通用回复");
        assertThat(generalAssistant.lastSystemPrompt).contains("当前已选择场景：通用对话秘书");
    }

    @Test
    void shouldExecuteTaskRequestWhenRoutingToTaskPlanning() {
        StubAssistantScene generalAssistant = new StubAssistantScene(AssistantSceneType.GENERAL, "通用回复");
        StubAssistantScene ragAssistant = new StubAssistantScene(AssistantSceneType.RAG, "知识库回答");
        StubAssistantScene toolAssistant = new StubAssistantScene(AssistantSceneType.TOOL, "工具回复");
        StubTaskPlanningApplicationService taskPlanningApplicationService = new StubTaskPlanningApplicationService();
        StubTaskExecutionApplicationService taskExecutionApplicationService = new StubTaskExecutionApplicationService("任务执行完成");
        AssistantOrchestratorService service = new AssistantOrchestratorService(
                List.of(generalAssistant, ragAssistant, toolAssistant),
                assistantPromptPolicy,
                createDecisionMaker("complex_task", AssistantSceneType.GENERAL),
                conversationContextService,
                taskPlanningApplicationService,
                taskExecutionApplicationService);

        ChatResponse response = service.chat("帮我做一个行业研究计划并输出报告", "m4");

        assertThat(response.conversationId()).isEqualTo("m4");
        assertThat(response.content()).contains("我将按以下步骤处理");
        assertThat(response.content()).contains("任务执行完成");
    }

    @Test
    void shouldUseMainSecretaryJudgementForComplexTask() {
        StubAssistantScene generalAssistant = new StubAssistantScene(AssistantSceneType.GENERAL, "通用回复");
        StubAssistantScene ragAssistant = new StubAssistantScene(AssistantSceneType.RAG, "知识库回答");
        StubAssistantScene toolAssistant = new StubAssistantScene(AssistantSceneType.TOOL, "工具回复");
        StubTaskPlanningApplicationService taskPlanningApplicationService = new StubTaskPlanningApplicationService();
        StubTaskExecutionApplicationService taskExecutionApplicationService = new StubTaskExecutionApplicationService("任务执行完成");
        AssistantOrchestratorService service = new AssistantOrchestratorService(
                List.of(generalAssistant, ragAssistant, toolAssistant),
                assistantPromptPolicy,
                createDecisionMaker("complex_task", AssistantSceneType.GENERAL),
                conversationContextService,
                taskPlanningApplicationService,
                taskExecutionApplicationService);

        ChatResponse response = service.chat("帮我系统整理一份武汉一日游安排，并给出出行建议", "m5");

        assertThat(response.conversationId()).isEqualTo("m5");
        assertThat(response.content()).contains("我将按以下步骤处理");
    }

    @Test
    void shouldNotTreatFollowUpQuestionAboutPreviousOutputAsComplexTask() {
        StubAssistantScene generalAssistant = new StubAssistantScene(AssistantSceneType.GENERAL, "这是对上一轮输出的直接说明");
        StubAssistantScene ragAssistant = new StubAssistantScene(AssistantSceneType.RAG, "知识库回答");
        StubAssistantScene toolAssistant = new StubAssistantScene(AssistantSceneType.TOOL, "工具回复");
        StubTaskPlanningApplicationService taskPlanningApplicationService = new StubTaskPlanningApplicationService();
        StubTaskExecutionApplicationService taskExecutionApplicationService = new StubTaskExecutionApplicationService("任务执行完成");
        AssistantOrchestratorService service = new AssistantOrchestratorService(
                List.of(generalAssistant, ragAssistant, toolAssistant),
                assistantPromptPolicy,
                createDecisionMaker("simple_chat", AssistantSceneType.GENERAL),
                conversationContextService,
                taskPlanningApplicationService,
                taskExecutionApplicationService);

        ChatResponse response = service.chat("你刚刚生成什么文档", "m5-follow-up");

        assertThat(response.conversationId()).isEqualTo("m5-follow-up");
        assertThat(response.content()).isEqualTo("这是对上一轮输出的直接说明");
        assertThat(response.content()).doesNotContain("我将按以下步骤处理");
    }

    @Test
    void streamChatShouldEmitPlanMessageBeforeExecutionForComplexTask() {
        StubAssistantScene generalAssistant = new StubAssistantScene(AssistantSceneType.GENERAL, "通用回复");
        StubAssistantScene ragAssistant = new StubAssistantScene(AssistantSceneType.RAG, "知识库回答");
        StubAssistantScene toolAssistant = new StubAssistantScene(AssistantSceneType.TOOL, "工具回复");
        StubTaskPlanningApplicationService taskPlanningApplicationService = new StubTaskPlanningApplicationService();
        StubTaskExecutionApplicationService taskExecutionApplicationService = new StubTaskExecutionApplicationService("任务执行完成");
        AssistantOrchestratorService service = new AssistantOrchestratorService(
                List.of(generalAssistant, ragAssistant, toolAssistant),
                assistantPromptPolicy,
                createDecisionMaker("complex_task", AssistantSceneType.GENERAL),
                conversationContextService,
                taskPlanningApplicationService,
                taskExecutionApplicationService);

        ChatStreamChunk chunk = service.streamChat("帮我搜索武汉天气并生成 pdf", "m6");
        List<ChatStreamEvent> events = chunk.chunks().collectList().block();

        assertThat(events).isNotEmpty();
        assertThat(events.get(0).content()).contains("我将按以下步骤处理");
        assertThat(events).extracting(ChatStreamEvent::kind).contains("status", "document");
        assertThat(events)
                .filteredOn(event -> "status".equals(event.kind()))
                .anySatisfy(event -> {
                    assertThat(event.phase()).isEqualTo("tool");
                    assertThat(event.status()).isEqualTo("running");
                    assertThat(event.toolName()).isEqualTo("网页搜索");
                    assertThat(event.round()).isEqualTo(1);
                    assertThat(event.actionType()).isEqualTo("TOOL");
                    assertThat(event.durationMs()).isNull();
                    assertThat(event.errorMessage()).isNull();
                });
    }

    @Test
    void streamChatShouldEmitSourcesForComplexTask() {
        StubAssistantScene generalAssistant = new StubAssistantScene(AssistantSceneType.GENERAL, "通用回复");
        StubAssistantScene ragAssistant = new StubAssistantScene(AssistantSceneType.RAG, "知识库回答");
        StubAssistantScene toolAssistant = new StubAssistantScene(AssistantSceneType.TOOL, "工具回复");
        StubTaskPlanningApplicationService taskPlanningApplicationService = new StubTaskPlanningApplicationService();
        RagSource source = new RagSource("doc-1", "AI-智能体构建-总结.md", 2, "ReAct 是当前最主流模式");
        StubTaskExecutionApplicationService taskExecutionApplicationService =
                new StubTaskExecutionApplicationService("任务执行完成", List.of(source));
        AssistantOrchestratorService service = new AssistantOrchestratorService(
                List.of(generalAssistant, ragAssistant, toolAssistant),
                assistantPromptPolicy,
                createDecisionMaker("complex_task", AssistantSceneType.GENERAL),
                conversationContextService,
                taskPlanningApplicationService,
                taskExecutionApplicationService);

        ChatStreamChunk chunk = service.streamChat("如何更好设计 agent 系统", "m-sources");
        List<ChatStreamEvent> events = chunk.chunks().collectList().block();

        assertThat(events).extracting(ChatStreamEvent::kind).contains("sources");
        assertThat(events)
                .filteredOn(event -> "sources".equals(event.kind()))
                .singleElement()
                .satisfies(event -> assertThat(event.sources()).containsExactly(source));
    }

    @Test
    void shouldPassRecentConversationContextIntoTaskPlanning() {
        chatMemoryRepository.saveAll("m7", List.of(
                UserMessage.builder().text("列出湖北2024年支持中小企业数字化转型的3条核心政策").build(),
                AssistantMessage.builder().content("这里是上一轮已经整理好的政策摘要内容").build()
        ));
        StubAssistantScene generalAssistant = new StubAssistantScene(AssistantSceneType.GENERAL, "通用回复");
        StubAssistantScene ragAssistant = new StubAssistantScene(AssistantSceneType.RAG, "知识库回答");
        StubAssistantScene toolAssistant = new StubAssistantScene(AssistantSceneType.TOOL, "工具回复");
        RecordingTaskPlanningApplicationService taskPlanningApplicationService = new RecordingTaskPlanningApplicationService();
        StubTaskExecutionApplicationService taskExecutionApplicationService = new StubTaskExecutionApplicationService("任务执行完成");
        AssistantOrchestratorService service = new AssistantOrchestratorService(
                List.of(generalAssistant, ragAssistant, toolAssistant),
                assistantPromptPolicy,
                createDecisionMaker("complex_task", AssistantSceneType.GENERAL),
                conversationContextService,
                taskPlanningApplicationService,
                taskExecutionApplicationService);

        service.chat("生成pdf", "m7");

        assertThat(taskPlanningApplicationService.lastPlanningMessage).contains("当前用户请求：");
        assertThat(taskPlanningApplicationService.lastPlanningMessage).contains("生成pdf");
        assertThat(taskPlanningApplicationService.lastPlanningMessage).contains("最近对话上下文：");
        assertThat(taskPlanningApplicationService.lastPlanningMessage).contains("这里是上一轮已经整理好的政策摘要内容");
    }

    private static final class StubAssistantScene implements AssistantScene {

        private final AssistantSceneType sceneType;
        private final String content;
        private String lastSystemPrompt = "";

        private StubAssistantScene(AssistantSceneType sceneType, String content) {
            this.sceneType = sceneType;
            this.content = content;
        }

        @Override
        public AssistantSceneType type() {
            return sceneType;
        }

        @Override
        public ChatResponse chat(String message, String conversationId) {
            return new ChatResponse(conversationId, content);
        }

        @Override
        public ChatResponse chat(String message, String conversationId, String systemPrompt) {
            this.lastSystemPrompt = systemPrompt;
            return new ChatResponse(conversationId, content);
        }
    }

    private static class StubTaskPlanningApplicationService extends TaskPlanningApplicationService {

        private StubTaskPlanningApplicationService() {
            super(null);
        }

        @Override
        public TaskPlanResponse plan(String message, String conversationId) {
            return new TaskPlanResponse(
                    conversationId,
                    "综合任务",
                    "完成任务",
                    List.of("理解需求", "检索信息", "整理结果"),
                    List.of("GENERAL", "TOOL", "RAG"),
                    "ANSWER"
            );
        }
    }

    private static final class RecordingTaskPlanningApplicationService extends StubTaskPlanningApplicationService {

        private String lastPlanningMessage = "";

        @Override
        public TaskPlanResponse plan(String message, String conversationId) {
            this.lastPlanningMessage = message;
            return super.plan(message, conversationId);
        }
    }

    private static final class StubTaskExecutionApplicationService extends TaskExecutionApplicationService {

        private final String content;
        private final List<RagSource> sources;
        private String lastMessage = "";

        private StubTaskExecutionApplicationService(String content) {
            this(content, List.of());
        }

        private StubTaskExecutionApplicationService(String content, List<RagSource> sources) {
            super(null, null, null, null, new PdfGenerateTools(Path.of("generated", "stub-pdfs"), (html, output) -> output));
            this.content = content;
            this.sources = sources;
        }

        @Override
        public ChatResponse chat(String message, String conversationId) {
            this.lastMessage = message;
            return new ChatResponse(conversationId, content);
        }

        @Override
        public Flux<TaskExecutionStreamEvent> streamExecute(String message, String conversationId) {
            this.lastMessage = message;
            return Flux.empty();
        }

        @Override
        public TaskExecutionResponse execute(TaskPlanResponse planResponse) {
            return new TaskExecutionResponse(
                    planResponse.conversationId(),
                    planResponse.taskType(),
                    planResponse.goal(),
                    true,
                    List.of(),
                    "",
                    "",
                    content,
                    sources
            );
        }

        @Override
        public Flux<TaskExecutionStreamEvent> streamExecute(TaskPlanResponse planResponse) {
            return Flux.just(
                    TaskExecutionStreamEvent.status("task", "任务执行", "running", "正在理解需求", 0, 3),
                    TaskExecutionStreamEvent.status("tool", "网页搜索", "running", "网页搜索调用中", 1, 3, 1, "TOOL", null, "网页搜索", null, null),
                    TaskExecutionStreamEvent.done(new TaskExecutionResponse(
                            planResponse.conversationId(),
                            planResponse.taskType(),
                            planResponse.goal(),
                            true,
                            List.of(),
                            "# 调研报告\n\n- 结论 A\n- 结论 B",
                            "",
                            content,
                            sources
                    ))
            );
        }
    }

    private AssistantDispatchDecisionMaker createDecisionMaker(String interactionType, AssistantSceneType capabilityType) {
        return (message, conversationId) -> new AssistantDispatchDecision(interactionType, capabilityType, "stub");
    }
}
