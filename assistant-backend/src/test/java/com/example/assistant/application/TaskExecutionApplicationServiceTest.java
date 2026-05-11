package com.example.assistant.application;

import com.example.assistant.domain.chat.ChatResponse;
import com.example.assistant.domain.chat.TaskExecutionResponse;
import com.example.assistant.domain.chat.TaskExecutionStreamEvent;
import com.example.assistant.domain.chat.TaskPlanResponse;
import com.example.assistant.domain.rag.RagSource;
import com.example.assistant.tools.PdfGenerateTools;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class TaskExecutionApplicationServiceTest {

    @Test
    void shouldEmitTaskExecutionStageStatusWhileStreaming() {
        TaskPlanningApplicationService taskPlanningApplicationService = mock(TaskPlanningApplicationService.class);
        ToolChatApplicationService toolChatApplicationService = mock(ToolChatApplicationService.class);
        RagChatApplicationService ragChatApplicationService = mock(RagChatApplicationService.class);
        DocumentGenerationApplicationService documentGenerationApplicationService = mock(DocumentGenerationApplicationService.class);
        PdfGenerateTools pdfGenerateTools = new PdfGenerateTools(Path.of("generated", "test-pdfs"), (html, output) -> output);

        when(taskPlanningApplicationService.plan("research assistant product", "stream-1"))
                .thenReturn(new TaskPlanResponse(
                        "stream-1",
                        "REPORT",
                        "Finish assistant product research",
                        List.of("WebSearch", "Knowledge Context"),
                        List.of("TOOL", "RAG"),
                        "REPORT"));
        when(toolChatApplicationService.chat("WebSearch", "stream-1"))
                .thenReturn(new ChatResponse("stream-1", "found 3 sources"));
        when(ragChatApplicationService.chat("Knowledge Context", "stream-1"))
                .thenReturn(new ChatResponse("stream-1", "added knowledge context"));
        when(documentGenerationApplicationService.generate(
                "REPORT",
                "Finish assistant product research",
                List.of("found 3 sources", "added knowledge context"),
                "REPORT",
                "stream-1"))
                .thenReturn("final report");

        TaskExecutionApplicationService service = new TaskExecutionApplicationService(
                taskPlanningApplicationService,
                ragChatApplicationService,
                toolChatApplicationService,
                documentGenerationApplicationService,
                pdfGenerateTools,
                true);

        List<TaskExecutionStreamEvent> events = service.streamExecute("research assistant product", "stream-1")
                .collectList()
                .block();

        assertThat(events).isNotNull();
        assertThat(events).extracting(TaskExecutionStreamEvent::kind).contains("status", "done");
        assertThat(events.stream().filter(event -> "status".equals(event.kind())).map(TaskExecutionStreamEvent::name))
                .contains("WebSearch", "Knowledge Context");
        assertThat(events.stream().filter(event -> "status".equals(event.kind())).map(TaskExecutionStreamEvent::message))
                .contains("正在执行 网页搜索", "网页搜索 已完成");
        assertThat(events.stream().filter(event -> "status".equals(event.kind())).map(TaskExecutionStreamEvent::status))
                .contains("running", "success");
        assertThat(events)
                .filteredOn(event -> "status".equals(event.kind()))
                .anySatisfy(event -> {
                    assertThat(event.stage()).isEqualTo("tool");
                    assertThat(event.toolName()).isEqualTo("网页搜索");
                    assertThat(event.status()).isEqualTo("running");
                })
                .anySatisfy(event -> {
                    assertThat(event.stage()).isEqualTo("tool");
                    assertThat(event.toolName()).isEqualTo("网页搜索");
                    assertThat(event.status()).isEqualTo("success");
                    assertThat(event.durationMs()).isGreaterThanOrEqualTo(0L);
                });

        TaskExecutionStreamEvent lastEvent = events.get(events.size() - 1);
        assertThat(lastEvent.kind()).isEqualTo("done");
        assertThat(lastEvent.result()).isNotNull();
        assertThat(lastEvent.result().success()).isTrue();
        assertThat(lastEvent.result().finalDocument()).isEqualTo("final report");
    }

    @Test
    void shouldEmitFailedToolStatusWhenToolSceneFailsWhileStreaming() {
        TaskPlanningApplicationService taskPlanningApplicationService = mock(TaskPlanningApplicationService.class);
        ToolChatApplicationService toolChatApplicationService = mock(ToolChatApplicationService.class);
        RagChatApplicationService ragChatApplicationService = mock(RagChatApplicationService.class);
        DocumentGenerationApplicationService documentGenerationApplicationService = mock(DocumentGenerationApplicationService.class);
        PdfGenerateTools pdfGenerateTools = new PdfGenerateTools(Path.of("generated", "test-pdfs"), (html, output) -> output);

        when(taskPlanningApplicationService.plan("run failed streaming task", "stream-failed-tool"))
                .thenReturn(new TaskPlanResponse(
                        "stream-failed-tool",
                        "REPORT",
                        "Run failed streaming task",
                        List.of("Search competitors"),
                        List.of("TOOL"),
                        "REPORT"));
        when(toolChatApplicationService.chat("Search competitors", "stream-failed-tool"))
                .thenThrow(new IllegalStateException("搜索服务暂不可用"));

        TaskExecutionApplicationService service = new TaskExecutionApplicationService(
                taskPlanningApplicationService,
                ragChatApplicationService,
                toolChatApplicationService,
                documentGenerationApplicationService,
                pdfGenerateTools,
                true);

        List<TaskExecutionStreamEvent> events = service.streamExecute("run failed streaming task", "stream-failed-tool")
                .collectList()
                .block();

        assertThat(events)
                .filteredOn(event -> "status".equals(event.kind()))
                .anySatisfy(event -> {
                    assertThat(event.stage()).isEqualTo("tool");
                    assertThat(event.toolName()).isEqualTo("网页搜索");
                    assertThat(event.status()).isEqualTo("failed");
                    assertThat(event.errorMessage()).isEqualTo("搜索服务暂不可用");
                });
        assertThat(events.get(events.size() - 1).kind()).isEqualTo("done");
        assertThat(events.get(events.size() - 1).result().success()).isFalse();
    }

    @Test
    void streamExecuteShouldNotBlockSubscriberThread() {
        TaskPlanningApplicationService taskPlanningApplicationService = mock(TaskPlanningApplicationService.class);
        ToolChatApplicationService toolChatApplicationService = mock(ToolChatApplicationService.class);
        RagChatApplicationService ragChatApplicationService = mock(RagChatApplicationService.class);
        DocumentGenerationApplicationService documentGenerationApplicationService = mock(DocumentGenerationApplicationService.class);
        PdfGenerateTools pdfGenerateTools = new PdfGenerateTools(Path.of("generated", "test-pdfs"), (html, output) -> output);

        when(taskPlanningApplicationService.plan("slow streaming task", "stream-async"))
                .thenReturn(new TaskPlanResponse(
                        "stream-async",
                        "REPORT",
                        "Slow streaming task",
                        List.of("Slow Search"),
                        List.of("TOOL"),
                        "ANSWER"));
        when(toolChatApplicationService.chat("Slow Search", "stream-async"))
                .thenAnswer(invocation -> {
                    Thread.sleep(250);
                    return new ChatResponse("stream-async", "slow result");
                });

        TaskExecutionApplicationService service = new TaskExecutionApplicationService(
                taskPlanningApplicationService,
                ragChatApplicationService,
                toolChatApplicationService,
                documentGenerationApplicationService,
                pdfGenerateTools,
                true);

        long start = System.nanoTime();
        var subscription = service.streamExecute("slow streaming task", "stream-async").subscribe();
        long subscribeCost = Duration.ofNanos(System.nanoTime() - start).toMillis();
        subscription.dispose();

        assertThat(subscribeCost).isLessThan(320);
    }

    @Test
    void shouldExecutePlanSequentiallyAndGenerateFinalDocument() {
        TaskPlanningApplicationService taskPlanningApplicationService = mock(TaskPlanningApplicationService.class);
        ToolChatApplicationService toolChatApplicationService = mock(ToolChatApplicationService.class);
        RagChatApplicationService ragChatApplicationService = mock(RagChatApplicationService.class);
        DocumentGenerationApplicationService documentGenerationApplicationService = mock(DocumentGenerationApplicationService.class);
        PdfGenerateTools pdfGenerateTools = new PdfGenerateTools(Path.of("generated", "test-pdfs"), (html, output) -> output);

        when(taskPlanningApplicationService.plan("build market report", "exec-1"))
                .thenReturn(new TaskPlanResponse(
                        "exec-1",
                        "REPORT",
                        "Build market report",
                        List.of("Search competitors", "Add local knowledge"),
                        List.of("TOOL", "RAG"),
                        "REPORT"));
        when(toolChatApplicationService.chat("Search competitors", "exec-1"))
                .thenReturn(new ChatResponse("exec-1", "found competitor data"));
        when(ragChatApplicationService.chat("Add local knowledge", "exec-1"))
                .thenReturn(new ChatResponse("exec-1", "added local knowledge"));
        when(documentGenerationApplicationService.generate(
                "REPORT",
                "Build market report",
                List.of("found competitor data", "added local knowledge"),
                "REPORT",
                "exec-1"))
                .thenReturn("assistant industry report");

        TaskExecutionApplicationService service = new TaskExecutionApplicationService(
                taskPlanningApplicationService,
                ragChatApplicationService,
                toolChatApplicationService,
                documentGenerationApplicationService,
                pdfGenerateTools,
                true);

        TaskExecutionResponse response = service.execute("build market report", "exec-1");

        assertThat(response.conversationId()).isEqualTo("exec-1");
        assertThat(response.success()).isTrue();
        assertThat(response.steps()).hasSize(3);
        assertThat(response.steps().get(0).sceneType()).isEqualTo("TOOL");
        assertThat(response.steps().get(1).sceneType()).isEqualTo("RAG");
        assertThat(response.steps().get(2).sceneType()).isEqualTo("DOCUMENT");
        assertThat(response.finalDocument()).isEqualTo("assistant industry report");
        assertThat(response.pdfPath()).isBlank();
        assertThat(response.summary()).contains("2");
    }

    @Test
    void shouldSkipToolSceneWhenNetworkToolsDisabled() {
        TaskPlanningApplicationService taskPlanningApplicationService = mock(TaskPlanningApplicationService.class);
        ToolChatApplicationService toolChatApplicationService = mock(ToolChatApplicationService.class);
        RagChatApplicationService ragChatApplicationService = mock(RagChatApplicationService.class);
        DocumentGenerationApplicationService documentGenerationApplicationService = mock(DocumentGenerationApplicationService.class);
        PdfGenerateTools pdfGenerateTools = new PdfGenerateTools(Path.of("generated", "test-pdfs"), (html, output) -> output);

        when(taskPlanningApplicationService.plan("build market report", "exec-no-tool"))
                .thenReturn(new TaskPlanResponse(
                        "exec-no-tool",
                        "REPORT",
                        "Build market report",
                        List.of("Search competitors", "Add local knowledge"),
                        List.of("TOOL", "RAG"),
                        "REPORT"));
        when(ragChatApplicationService.chat("Add local knowledge", "exec-no-tool"))
                .thenReturn(new ChatResponse("exec-no-tool", "added local knowledge"));
        when(documentGenerationApplicationService.generate(
                "REPORT",
                "Build market report",
                List.of("added local knowledge"),
                "REPORT",
                "exec-no-tool"))
                .thenReturn("assistant industry report");

        TaskExecutionApplicationService service = new TaskExecutionApplicationService(
                taskPlanningApplicationService,
                ragChatApplicationService,
                toolChatApplicationService,
                documentGenerationApplicationService,
                pdfGenerateTools,
                false);

        TaskExecutionResponse response = service.execute("build market report", "exec-no-tool");

        assertThat(response.success()).isTrue();
        assertThat(response.steps()).hasSize(2);
        assertThat(response.steps().get(0).sceneType()).isEqualTo("RAG");
        assertThat(response.steps().get(1).sceneType()).isEqualTo("DOCUMENT");
        verifyNoInteractions(toolChatApplicationService);
    }

    @Test
    void shouldGeneratePdfWhenFinalOutputTypeIsPdf() {
        TaskPlanningApplicationService taskPlanningApplicationService = mock(TaskPlanningApplicationService.class);
        ToolChatApplicationService toolChatApplicationService = mock(ToolChatApplicationService.class);
        RagChatApplicationService ragChatApplicationService = mock(RagChatApplicationService.class);
        DocumentGenerationApplicationService documentGenerationApplicationService = mock(DocumentGenerationApplicationService.class);
        PdfGenerateTools pdfGenerateTools = mock(PdfGenerateTools.class);

        when(taskPlanningApplicationService.plan("export pdf report", "exec-pdf"))
                .thenReturn(new TaskPlanResponse(
                        "exec-pdf",
                        "REPORT",
                        "Export report as pdf",
                        List.of("Search competitors"),
                        List.of("TOOL"),
                        "PDF"));
        when(toolChatApplicationService.chat("Search competitors", "exec-pdf"))
                .thenReturn(new ChatResponse("exec-pdf", "found competitor data"));
        when(documentGenerationApplicationService.generate(
                "REPORT",
                "Export report as pdf",
                List.of("found competitor data"),
                "PDF",
                "exec-pdf"))
                .thenReturn("# Report");
        when(pdfGenerateTools.generatePdf("# Report", "REPORT", true))
                .thenReturn("C:\\generated\\pdfs\\report.pdf");

        TaskExecutionApplicationService service = new TaskExecutionApplicationService(
                taskPlanningApplicationService,
                ragChatApplicationService,
                toolChatApplicationService,
                documentGenerationApplicationService,
                pdfGenerateTools,
                true);

        TaskExecutionResponse response = service.execute("export pdf report", "exec-pdf");

        assertThat(response.success()).isTrue();
        assertThat(response.steps()).hasSize(3);
        assertThat(response.steps().get(2).sceneType()).isEqualTo("PDF");
        assertThat(response.pdfPath()).isEqualTo("C:\\generated\\pdfs\\report.pdf");
    }

    @Test
    void shouldStopAndReturnFailureWhenSceneExecutionFails() {
        TaskPlanningApplicationService taskPlanningApplicationService = mock(TaskPlanningApplicationService.class);
        ToolChatApplicationService toolChatApplicationService = mock(ToolChatApplicationService.class);
        RagChatApplicationService ragChatApplicationService = mock(RagChatApplicationService.class);
        DocumentGenerationApplicationService documentGenerationApplicationService = mock(DocumentGenerationApplicationService.class);
        PdfGenerateTools pdfGenerateTools = new PdfGenerateTools(Path.of("generated", "test-pdfs"), (html, output) -> output);

        when(taskPlanningApplicationService.plan("run failed task", "exec-2"))
                .thenReturn(new TaskPlanResponse(
                        "exec-2",
                        "REPORT",
                        "Run failed task",
                        List.of("Search competitors"),
                        List.of("TOOL"),
                        "REPORT"));
        when(toolChatApplicationService.chat("Search competitors", "exec-2"))
                .thenThrow(new IllegalStateException("tool unavailable"));

        TaskExecutionApplicationService service = new TaskExecutionApplicationService(
                taskPlanningApplicationService,
                ragChatApplicationService,
                toolChatApplicationService,
                documentGenerationApplicationService,
                pdfGenerateTools,
                true);

        TaskExecutionResponse response = service.execute("run failed task", "exec-2");

        assertThat(response.success()).isFalse();
        assertThat(response.steps()).hasSize(1);
        assertThat(response.steps().get(0).status()).isEqualTo("FAILED");
        assertThat(response.steps().get(0).errorMessage()).isEqualTo("tool unavailable");
        assertThat(response.finalDocument()).isBlank();
        assertThat(response.pdfPath()).isBlank();
    }

    @Test
    void shouldContinueWithToolObservationWhenRagSceneFails() {
        TaskPlanningApplicationService taskPlanningApplicationService = mock(TaskPlanningApplicationService.class);
        ToolChatApplicationService toolChatApplicationService = mock(ToolChatApplicationService.class);
        RagChatApplicationService ragChatApplicationService = mock(RagChatApplicationService.class);
        DocumentGenerationApplicationService documentGenerationApplicationService = mock(DocumentGenerationApplicationService.class);
        PdfGenerateTools pdfGenerateTools = mock(PdfGenerateTools.class);

        when(taskPlanningApplicationService.plan("collect chongqing attractions", "react-rag-fallback"))
                .thenReturn(new TaskPlanResponse(
                        "react-rag-fallback",
                        "TRAVEL_RESEARCH",
                        "Collect Chongqing attraction opening hours and tickets",
                        List.of("Search local knowledge", "Search official web information"),
                        List.of("RAG", "TOOL"),
                        "ANSWER"));
        when(ragChatApplicationService.chat("Search local knowledge", "react-rag-fallback"))
                .thenThrow(new IllegalStateException("Pinecone TLS negotiation failed"));
        when(toolChatApplicationService.chat("Search official web information", "react-rag-fallback"))
                .thenReturn(new ChatResponse("react-rag-fallback", "web search found attraction information"));

        TaskExecutionApplicationService service = new TaskExecutionApplicationService(
                taskPlanningApplicationService,
                ragChatApplicationService,
                toolChatApplicationService,
                documentGenerationApplicationService,
                pdfGenerateTools,
                true);

        TaskExecutionResponse response = service.execute("collect chongqing attractions", "react-rag-fallback");

        assertThat(response.success()).isTrue();
        assertThat(response.steps()).hasSize(2);
        assertThat(response.steps().get(0).sceneType()).isEqualTo("RAG");
        assertThat(response.steps().get(0).status()).isEqualTo("FAILED");
        assertThat(response.steps().get(0).errorMessage()).isEqualTo("Pinecone TLS negotiation failed");
        assertThat(response.steps().get(1).sceneType()).isEqualTo("TOOL");
        assertThat(response.steps().get(1).status()).isEqualTo("SUCCESS");
        assertThat(response.summary()).contains("web search found attraction information");
    }

    @Test
    void shouldAddToolFallbackWhenOnlyRagFailsForRealtimeGoal() {
        TaskPlanningApplicationService taskPlanningApplicationService = mock(TaskPlanningApplicationService.class);
        ToolChatApplicationService toolChatApplicationService = mock(ToolChatApplicationService.class);
        RagChatApplicationService ragChatApplicationService = mock(RagChatApplicationService.class);
        DocumentGenerationApplicationService documentGenerationApplicationService = mock(DocumentGenerationApplicationService.class);
        PdfGenerateTools pdfGenerateTools = mock(PdfGenerateTools.class);

        when(taskPlanningApplicationService.plan("collect chongqing travel info", "react-rag-only"))
                .thenReturn(new TaskPlanResponse(
                        "react-rag-only",
                        "TRAVEL_RESEARCH",
                        "搜集重庆热门旅游景点开放时间、门票和交通方式",
                        List.of("Search local knowledge"),
                        List.of("RAG"),
                        "ANSWER"));
        when(ragChatApplicationService.chat("Search local knowledge", "react-rag-only"))
                .thenThrow(new IllegalStateException("Pinecone TLS negotiation failed"));
        when(toolChatApplicationService.chat("继续通过联网搜索补充：搜集重庆热门旅游景点开放时间、门票和交通方式", "react-rag-only"))
                .thenReturn(new ChatResponse("react-rag-only", "web fallback found travel information"));

        TaskExecutionApplicationService service = new TaskExecutionApplicationService(
                taskPlanningApplicationService,
                ragChatApplicationService,
                toolChatApplicationService,
                documentGenerationApplicationService,
                pdfGenerateTools,
                true);

        TaskExecutionResponse response = service.execute("collect chongqing travel info", "react-rag-only");

        assertThat(response.success()).isTrue();
        assertThat(response.steps()).hasSize(2);
        assertThat(response.steps().get(0).sceneType()).isEqualTo("RAG");
        assertThat(response.steps().get(0).status()).isEqualTo("FAILED");
        assertThat(response.steps().get(1).sceneType()).isEqualTo("TOOL");
        assertThat(response.steps().get(1).status()).isEqualTo("SUCCESS");
        assertThat(response.summary()).contains("web fallback found travel information");
    }

    @Test
    void shouldLimitBusinessScenesByConfiguredMaxRounds() {
        TaskPlanningApplicationService taskPlanningApplicationService = mock(TaskPlanningApplicationService.class);
        ToolChatApplicationService toolChatApplicationService = mock(ToolChatApplicationService.class);
        RagChatApplicationService ragChatApplicationService = mock(RagChatApplicationService.class);
        DocumentGenerationApplicationService documentGenerationApplicationService = mock(DocumentGenerationApplicationService.class);
        PdfGenerateTools pdfGenerateTools = mock(PdfGenerateTools.class);

        when(taskPlanningApplicationService.plan("run many steps", "react-max-rounds"))
                .thenReturn(new TaskPlanResponse(
                        "react-max-rounds",
                        "RESEARCH",
                        "Run many steps",
                        List.of("step 1", "step 2", "step 3"),
                        List.of("GENERAL", "GENERAL", "GENERAL"),
                        "ANSWER"));

        TaskExecutionApplicationService service = new TaskExecutionApplicationService(
                taskPlanningApplicationService,
                ragChatApplicationService,
                toolChatApplicationService,
                documentGenerationApplicationService,
                pdfGenerateTools,
                true,
                2);

        TaskExecutionResponse response = service.execute("run many steps", "react-max-rounds");

        assertThat(response.success()).isTrue();
        assertThat(response.steps()).hasSize(2);
        assertThat(response.summary()).contains("step 1").contains("step 2").doesNotContain("step 3");
        verifyNoInteractions(ragChatApplicationService);
        verifyNoInteractions(toolChatApplicationService);
    }

    @Test
    void shouldNotGenerateDocumentWhenFinalOutputTypeIsAnswer() {
        TaskPlanningApplicationService taskPlanningApplicationService = mock(TaskPlanningApplicationService.class);
        ToolChatApplicationService toolChatApplicationService = mock(ToolChatApplicationService.class);
        RagChatApplicationService ragChatApplicationService = mock(RagChatApplicationService.class);
        DocumentGenerationApplicationService documentGenerationApplicationService = mock(DocumentGenerationApplicationService.class);
        PdfGenerateTools pdfGenerateTools = mock(PdfGenerateTools.class);

        when(taskPlanningApplicationService.plan("answer directly", "exec-answer"))
                .thenReturn(new TaskPlanResponse(
                        "exec-answer",
                        "ANSWER",
                        "Give a direct answer",
                        List.of("Collect key points"),
                        List.of("RAG"),
                        "ANSWER"));
        when(ragChatApplicationService.chat("Collect key points", "exec-answer"))
                .thenReturn(new ChatResponse("exec-answer", "核心结论：适合直接回复"));

        TaskExecutionApplicationService service = new TaskExecutionApplicationService(
                taskPlanningApplicationService,
                ragChatApplicationService,
                toolChatApplicationService,
                documentGenerationApplicationService,
                pdfGenerateTools,
                true);

        TaskExecutionResponse response = service.execute("answer directly", "exec-answer");

        assertThat(response.success()).isTrue();
        assertThat(response.steps()).hasSize(1);
        assertThat(response.steps().get(0).sceneType()).isEqualTo("RAG");
        assertThat(response.finalDocument()).isBlank();
        assertThat(response.summary()).contains("直接回复");
        verifyNoInteractions(documentGenerationApplicationService);
        verifyNoInteractions(pdfGenerateTools);
    }

    @Test
    void shouldSynthesizeMultiStepAnswerInsteadOfConcatenatingStepAnswers() {
        TaskPlanningApplicationService taskPlanningApplicationService = mock(TaskPlanningApplicationService.class);
        ToolChatApplicationService toolChatApplicationService = mock(ToolChatApplicationService.class);
        RagChatApplicationService ragChatApplicationService = mock(RagChatApplicationService.class);
        DocumentGenerationApplicationService documentGenerationApplicationService = mock(DocumentGenerationApplicationService.class);
        PdfGenerateTools pdfGenerateTools = mock(PdfGenerateTools.class);

        when(taskPlanningApplicationService.plan("design agent system", "exec-synthesis"))
                .thenReturn(new TaskPlanResponse(
                        "exec-synthesis",
                        "ARCHITECTURE_DESIGN",
                        "更好设计 Agent 系统",
                        List.of("梳理核心维度", "对比架构范式"),
                        List.of("GENERAL", "RAG"),
                        "ANSWER"));
        when(ragChatApplicationService.chat("对比架构范式", "exec-synthesis"))
                .thenReturn(new ChatResponse("exec-synthesis", "RAG 子回答"));
        when(documentGenerationApplicationService.generate(
                "ARCHITECTURE_DESIGN",
                "更好设计 Agent 系统",
                List.of("梳理核心维度", "RAG 子回答"),
                "ANSWER",
                "exec-synthesis"))
                .thenReturn("综合后的最终回答");

        TaskExecutionApplicationService service = new TaskExecutionApplicationService(
                taskPlanningApplicationService,
                ragChatApplicationService,
                toolChatApplicationService,
                documentGenerationApplicationService,
                pdfGenerateTools,
                true);

        TaskExecutionResponse response = service.execute("design agent system", "exec-synthesis");

        assertThat(response.success()).isTrue();
        assertThat(response.summary()).isEqualTo("综合后的最终回答");
        assertThat(response.summary()).doesNotContain("梳理核心维度RAG 子回答");
    }

    @Test
    void shouldCollectRagSourcesFromTaskExecution() {
        TaskPlanningApplicationService taskPlanningApplicationService = mock(TaskPlanningApplicationService.class);
        ToolChatApplicationService toolChatApplicationService = mock(ToolChatApplicationService.class);
        RagChatApplicationService ragChatApplicationService = mock(RagChatApplicationService.class);
        DocumentGenerationApplicationService documentGenerationApplicationService = mock(DocumentGenerationApplicationService.class);
        PdfGenerateTools pdfGenerateTools = mock(PdfGenerateTools.class);
        RagSource source = new RagSource("doc-1", "AI-智能体构建-总结.md", 2, "ReAct 是当前最主流模式");

        when(taskPlanningApplicationService.plan("design agent system with sources", "exec-sources"))
                .thenReturn(new TaskPlanResponse(
                        "exec-sources",
                        "ARCHITECTURE_DESIGN",
                        "设计 Agent 系统",
                        List.of("检索内部知识"),
                        List.of("RAG"),
                        "ANSWER"));
        when(ragChatApplicationService.chat("检索内部知识", "exec-sources"))
                .thenReturn(new ChatResponse("exec-sources", "RAG 子回答", List.of(source)));

        TaskExecutionApplicationService service = new TaskExecutionApplicationService(
                taskPlanningApplicationService,
                ragChatApplicationService,
                toolChatApplicationService,
                documentGenerationApplicationService,
                pdfGenerateTools,
                true);

        TaskExecutionResponse response = service.execute("design agent system with sources", "exec-sources");

        assertThat(response.sources()).containsExactly(source);
    }

    @Test
    void shouldReturnFailedStepWhenToolSceneThrowsIllegalArgumentException() {
        TaskPlanningApplicationService taskPlanningApplicationService = mock(TaskPlanningApplicationService.class);
        ToolChatApplicationService toolChatApplicationService = mock(ToolChatApplicationService.class);
        RagChatApplicationService ragChatApplicationService = mock(RagChatApplicationService.class);
        DocumentGenerationApplicationService documentGenerationApplicationService = mock(DocumentGenerationApplicationService.class);
        PdfGenerateTools pdfGenerateTools = new PdfGenerateTools(Path.of("generated", "test-pdfs"), (html, output) -> output);

        when(taskPlanningApplicationService.plan("collect company exam rankings", "exec-3"))
                .thenReturn(new TaskPlanResponse(
                        "exec-3",
                        "REPORT",
                        "Collect company exam rankings",
                        List.of("Search ranking information"),
                        List.of("TOOL"),
                        "REPORT"));
        when(toolChatApplicationService.chat("Search ranking information", "exec-3"))
                .thenThrow(new IllegalArgumentException("toolName cannot be null or empty"));

        TaskExecutionApplicationService service = new TaskExecutionApplicationService(
                taskPlanningApplicationService,
                ragChatApplicationService,
                toolChatApplicationService,
                documentGenerationApplicationService,
                pdfGenerateTools,
                true);

        TaskExecutionResponse response = service.execute("collect company exam rankings", "exec-3");

        assertThat(response.success()).isFalse();
        assertThat(response.steps()).hasSize(1);
        assertThat(response.steps().get(0).sceneType()).isEqualTo("TOOL");
        assertThat(response.steps().get(0).status()).isEqualTo("FAILED");
        assertThat(response.steps().get(0).errorMessage()).isEqualTo("toolName cannot be null or empty");
    }
}
