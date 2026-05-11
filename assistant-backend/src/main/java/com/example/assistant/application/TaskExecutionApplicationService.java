package com.example.assistant.application;

import com.example.assistant.domain.chat.ChatResponse;
import com.example.assistant.domain.chat.StepOutcome;
import com.example.assistant.domain.chat.TaskExecutionResponse;
import com.example.assistant.domain.chat.TaskExecutionStepResult;
import com.example.assistant.domain.chat.TaskExecutionStreamEvent;
import com.example.assistant.domain.chat.TaskPlanResponse;
import com.example.assistant.domain.rag.RagSource;
import com.example.assistant.tools.PdfGenerateTools;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.FluxSink;
import reactor.core.scheduler.Schedulers;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class TaskExecutionApplicationService {

    private static final int DEFAULT_MAX_ROUNDS = 6;
    private static final int DEFAULT_MAX_ROUNDS_PER_STEP = 3;

    private final TaskPlanningApplicationService taskPlanningApplicationService;
    private final DocumentGenerationApplicationService documentGenerationApplicationService;
    private final PdfGenerateTools pdfGenerateTools;
    private final StepLoopExecutor stepLoopExecutor;
    private final boolean networkToolsEnabled;
    private final int maxRounds;

    @Autowired
    public TaskExecutionApplicationService(TaskPlanningApplicationService taskPlanningApplicationService,
                                           RagChatApplicationService ragChatApplicationService,
                                           ToolChatApplicationService toolChatApplicationService,
                                           DocumentGenerationApplicationService documentGenerationApplicationService,
                                           PdfGenerateTools pdfGenerateTools,
                                           StepLoopExecutor stepLoopExecutor,
                                           @Value("${assistant.task-execution.network-tools-enabled:false}") boolean networkToolsEnabled,
                                           @Value("${assistant.react.max-rounds:6}") int maxRounds) {
        this.taskPlanningApplicationService = taskPlanningApplicationService;
        this.documentGenerationApplicationService = documentGenerationApplicationService;
        this.pdfGenerateTools = pdfGenerateTools;
        this.stepLoopExecutor = stepLoopExecutor;
        this.networkToolsEnabled = networkToolsEnabled;
        this.maxRounds = Math.max(1, maxRounds);
    }

    TaskExecutionApplicationService(TaskPlanningApplicationService taskPlanningApplicationService,
                                    RagChatApplicationService ragChatApplicationService,
                                    ToolChatApplicationService toolChatApplicationService,
                                    DocumentGenerationApplicationService documentGenerationApplicationService,
                                    PdfGenerateTools pdfGenerateTools,
                                    boolean networkToolsEnabled) {
        this(taskPlanningApplicationService,
                ragChatApplicationService,
                toolChatApplicationService,
                documentGenerationApplicationService,
                pdfGenerateTools,
                networkToolsEnabled,
                DEFAULT_MAX_ROUNDS);
    }

    TaskExecutionApplicationService(TaskPlanningApplicationService taskPlanningApplicationService,
                                    RagChatApplicationService ragChatApplicationService,
                                    ToolChatApplicationService toolChatApplicationService,
                                    DocumentGenerationApplicationService documentGenerationApplicationService,
                                    PdfGenerateTools pdfGenerateTools,
                                    boolean networkToolsEnabled,
                                    int maxRounds) {
        this(taskPlanningApplicationService,
                ragChatApplicationService,
                toolChatApplicationService,
                documentGenerationApplicationService,
                pdfGenerateTools,
                new StepLoopExecutor(
                        new StepDecider(),
                        new ActionExecutor(ragChatApplicationService, toolChatApplicationService),
                        DEFAULT_MAX_ROUNDS_PER_STEP,
                        maxRounds
                ),
                networkToolsEnabled,
                maxRounds);
    }

    TaskExecutionApplicationService(TaskPlanningApplicationService taskPlanningApplicationService,
                                    RagChatApplicationService ragChatApplicationService,
                                    ToolChatApplicationService toolChatApplicationService,
                                    DocumentGenerationApplicationService documentGenerationApplicationService,
                                    PdfGenerateTools pdfGenerateTools) {
        this(taskPlanningApplicationService,
                ragChatApplicationService,
                toolChatApplicationService,
                documentGenerationApplicationService,
                pdfGenerateTools,
                new StepLoopExecutor(
                        new StepDecider(),
                        new ActionExecutor(ragChatApplicationService, toolChatApplicationService),
                        DEFAULT_MAX_ROUNDS_PER_STEP,
                        DEFAULT_MAX_ROUNDS
                ),
                false,
                DEFAULT_MAX_ROUNDS);
    }

    public TaskExecutionResponse execute(String message, String conversationId) {
        TaskPlanResponse planResponse = taskPlanningApplicationService.plan(message, conversationId);
        return execute(planResponse);
    }

    public TaskExecutionResponse execute(TaskPlanResponse planResponse) {
        ExecutionContext context = executeInternal(planResponse, null);
        return context.response();
    }

    public Flux<TaskExecutionStreamEvent> streamExecute(String message, String conversationId) {
        return Flux.<TaskExecutionStreamEvent>create(sink ->
                Schedulers.boundedElastic().schedule(() -> {
                    try {
                        TaskPlanResponse planResponse = taskPlanningApplicationService.plan(message, conversationId);
                        ExecutionContext context = executeInternal(planResponse, sink);
                        sink.next(TaskExecutionStreamEvent.done(context.response()));
                        sink.complete();
                    } catch (Exception exception) {
                        sink.error(exception);
                    }
                }), FluxSink.OverflowStrategy.BUFFER);
    }

    public Flux<TaskExecutionStreamEvent> streamExecute(TaskPlanResponse planResponse) {
        return Flux.<TaskExecutionStreamEvent>create(sink ->
                Schedulers.boundedElastic().schedule(() -> {
                    try {
                        ExecutionContext context = executeInternal(planResponse, sink);
                        sink.next(TaskExecutionStreamEvent.done(context.response()));
                        sink.complete();
                    } catch (Exception exception) {
                        sink.error(exception);
                    }
                }), FluxSink.OverflowStrategy.BUFFER);
    }

    public ChatResponse chat(String message, String conversationId) {
        TaskExecutionResponse response = execute(message, conversationId);
        return new ChatResponse(response.conversationId(), buildAssistantContent(response));
    }

    public ChatResponse chat(TaskPlanResponse planResponse) {
        TaskExecutionResponse response = execute(planResponse);
        return new ChatResponse(response.conversationId(), buildAssistantContent(response));
    }

    private ExecutionContext executeInternal(TaskPlanResponse planResponse,
                                             FluxSink<TaskExecutionStreamEvent> sink) {
        List<TaskExecutionStepResult> stepResults = new ArrayList<>();
        List<String> materials = new ArrayList<>();
        List<RagSource> sources = new ArrayList<>();
        List<ExecutionScene> businessScenes = resolveBusinessScenes(
                planResponse.recommendedSceneOrder(),
                planResponse.steps()
        );
        AtomicInteger totalRounds = new AtomicInteger();
        int totalSteps = businessScenes.size();

        emitStatus(sink, "task", "任务执行", "running", "任务执行开始", 0, totalSteps);

        for (int index = 0; index < businessScenes.size() && totalRounds.get() < maxRounds; index++) {
            ExecutionScene scene = businessScenes.get(index);
            StepOutcome outcome = stepLoopExecutor.execute(
                    index + 1,
                    scene.stepDescription(),
                    scene.sceneType(),
                    planResponse.goal(),
                    planResponse.conversationId(),
                    totalRounds,
                    sink,
                    totalSteps
            );
            for (var observation : outcome.observations()) {
                stepResults.add(new TaskExecutionStepResult(
                        observation.actionType().name(),
                        scene.stepDescription(),
                        observation.status().name(),
                        observation.content(),
                        observation.errorMessage()
                ));
            }
            if (outcome.success() && outcome.summary() != null && !outcome.summary().isBlank()) {
                materials.add(outcome.summary());
            }
            sources.addAll(outcome.sources());
            if (!outcome.success()
                    && shouldAddToolFallback(scene, planResponse, businessScenes, index, totalRounds.get())) {
                businessScenes.add(index + 1, new ExecutionScene("TOOL", buildToolFallbackStep(planResponse)));
                totalSteps = Math.min(businessScenes.size(), maxRounds);
            }
        }

        if (materials.isEmpty()) {
            TaskExecutionResponse failedResponse = new TaskExecutionResponse(
                    planResponse.conversationId(),
                    planResponse.taskType(),
                    planResponse.goal(),
                    false,
                    stepResults,
                    "",
                    "",
                    "任务执行失败，所有可用动作均未获得有效观察结果",
                    sources
            );
            return new ExecutionContext(planResponse, businessScenes, stepResults, materials, failedResponse);
        }

        String finalDocument = "";
        String synthesizedAnswer = "";
        if (shouldGenerateDocument(planResponse.finalOutputType())) {
            emitStatus(sink, "document", "文档生成", "running", "文档生成中", totalSteps, totalSteps);
            finalDocument = documentGenerationApplicationService.generate(
                    planResponse.taskType(),
                    planResponse.goal(),
                    materials,
                    planResponse.finalOutputType(),
                    planResponse.conversationId()
            );
            stepResults.add(new TaskExecutionStepResult("DOCUMENT", "生成最终文档", "SUCCESS", finalDocument, null));
            emitStatus(sink, "document", "文档生成", "success", "文档生成完成", totalSteps, totalSteps);
        } else if (shouldSynthesizeAnswer(planResponse.finalOutputType(), materials)) {
            synthesizedAnswer = documentGenerationApplicationService.generate(
                    planResponse.taskType(),
                    planResponse.goal(),
                    materials,
                    "ANSWER",
                    planResponse.conversationId()
            );
        }

        String pdfPath = "";
        if (shouldGeneratePdf(planResponse.finalOutputType())) {
            emitStatus(sink, "pdf", "PDF 导出", "running", "PDF 导出中", totalSteps, totalSteps);
            long startedAt = System.currentTimeMillis();
            emitToolStatus(sink, "PDF生成", "running", "正在生成 PDF", null, null, totalSteps, totalSteps);
            try {
                pdfPath = pdfGenerateTools.generatePdf(finalDocument, planResponse.taskType(), true);
                long durationMs = System.currentTimeMillis() - startedAt;
                stepResults.add(new TaskExecutionStepResult("PDF", "导出 PDF 文件", "SUCCESS", pdfPath, null));
                emitToolStatus(sink, "PDF生成", "success", "PDF 生成完成", durationMs, null, totalSteps, totalSteps);
                emitStatus(sink, "pdf", "PDF 导出", "success", "PDF 已生成", totalSteps, totalSteps);
            } catch (RuntimeException exception) {
                long durationMs = System.currentTimeMillis() - startedAt;
                stepResults.add(new TaskExecutionStepResult("PDF", "导出 PDF 文件", "FAILED", "", exception.getMessage()));
                emitToolStatus(sink, "PDF生成", "failed", "PDF 生成失败", durationMs, exception.getMessage(), totalSteps, totalSteps);
                emitStatus(sink, "pdf", "PDF 导出", "failed", "PDF 导出失败：" + exception.getMessage(), totalSteps, totalSteps);
                TaskExecutionResponse failedResponse = new TaskExecutionResponse(
                        planResponse.conversationId(),
                        planResponse.taskType(),
                        planResponse.goal(),
                        false,
                        stepResults,
                        finalDocument,
                        "",
                        "任务执行失败，失败步骤：导出 PDF 文件",
                        sources
                );
                return new ExecutionContext(planResponse, businessScenes, stepResults, materials, failedResponse);
            }
        }

        TaskExecutionResponse response = new TaskExecutionResponse(
                planResponse.conversationId(),
                planResponse.taskType(),
                planResponse.goal(),
                true,
                stepResults,
                finalDocument,
                pdfPath,
                buildCompletionMessage(businessScenes.size(), finalDocument, pdfPath, materials, planResponse.goal(), synthesizedAnswer),
                sources
        );
        return new ExecutionContext(planResponse, businessScenes, stepResults, materials, response);
    }

    public String buildAssistantContent(TaskExecutionResponse response) {
        String content = response.finalDocument().isBlank() ? response.summary() : response.finalDocument();
        if (!response.pdfPath().isBlank()) {
            content = content + "\n\nPDF 输出：" + response.pdfPath();
        }
        return content;
    }

    private void emitStatus(FluxSink<TaskExecutionStreamEvent> sink,
                            String stage,
                            String name,
                            String status,
                            String message,
                            Integer stepIndex,
                            Integer totalSteps) {
        if (sink == null) {
            return;
        }
        sink.next(TaskExecutionStreamEvent.status(stage, name, status, message, stepIndex, totalSteps));
    }

    private void emitToolStatus(FluxSink<TaskExecutionStreamEvent> sink,
                                String toolName,
                                String status,
                                String message,
                                Long durationMs,
                                String errorMessage,
                                Integer stepIndex,
                                Integer totalSteps) {
        if (sink == null) {
            return;
        }
        sink.next(TaskExecutionStreamEvent.status(
                "tool",
                toolName,
                status,
                message,
                stepIndex,
                totalSteps,
                toolName,
                durationMs,
                errorMessage
        ));
    }

    private boolean shouldGeneratePdf(String finalOutputType) {
        return finalOutputType != null && finalOutputType.trim().equalsIgnoreCase("PDF");
    }

    private boolean shouldGenerateDocument(String finalOutputType) {
        if (finalOutputType == null) {
            return false;
        }
        String normalized = finalOutputType.trim().toUpperCase();
        return "PDF".equals(normalized)
                || "REPORT".equals(normalized)
                || "DOC".equals(normalized)
                || "DOCUMENT".equals(normalized)
                || "MARKDOWN".equals(normalized);
    }

    private boolean shouldSynthesizeAnswer(String finalOutputType, List<String> materials) {
        return finalOutputType != null
                && finalOutputType.trim().equalsIgnoreCase("ANSWER")
                && materials != null
                && materials.size() > 1;
    }

    private String buildCompletionMessage(int businessStepCount,
                                          String finalDocument,
                                          String pdfPath,
                                          List<String> materials,
                                          String goal,
                                          String synthesizedAnswer) {
        if (pdfPath != null && !pdfPath.isBlank()) {
            return "任务执行完成，共执行 " + businessStepCount + " 个业务步骤，并导出 PDF。";
        }
        if (finalDocument != null && !finalDocument.isBlank()) {
            return "任务执行完成，共执行 " + businessStepCount + " 个业务步骤，并生成结果文档。";
        }
        if (synthesizedAnswer != null && !synthesizedAnswer.isBlank()) {
            return synthesizedAnswer;
        }
        String summary = summarizeMaterials(materials, goal);
        if (!summary.isBlank()) {
            return summary;
        }
        return "任务执行完成。";
    }

    private String summarizeMaterials(List<String> materials, String goal) {
        if (materials == null || materials.isEmpty()) {
            return goal == null ? "" : goal;
        }
        String joined = String.join("\n", materials).trim();
        if (!joined.isBlank()) {
            return joined;
        }
        return goal == null ? "" : goal;
    }

    private boolean shouldAddToolFallback(ExecutionScene failedScene,
                                          TaskPlanResponse planResponse,
                                          List<ExecutionScene> businessScenes,
                                          int currentIndex,
                                          int executedRounds) {
        return networkToolsEnabled
                && executedRounds < maxRounds
                && "RAG".equals(failedScene.sceneType())
                && !hasRemainingScene(businessScenes, currentIndex, "TOOL")
                && needsRealtimeInformation(planResponse.goal());
    }

    private boolean hasRemainingScene(List<ExecutionScene> businessScenes, int currentIndex, String sceneType) {
        for (int index = currentIndex + 1; index < businessScenes.size(); index++) {
            if (sceneType.equals(businessScenes.get(index).sceneType())) {
                return true;
            }
        }
        return false;
    }

    private boolean needsRealtimeInformation(String goal) {
        if (goal == null || goal.isBlank()) {
            return false;
        }
        String normalized = goal.toLowerCase();
        return containsAny(normalized,
                "最新", "实时", "目前", "现在", "今天", "官网", "网页",
                "旅游", "景点", "开放时间", "门票", "交通方式", "游览建议", "攻略",
                "新闻", "价格", "票价", "预约");
    }

    private boolean containsAny(String value, String... keywords) {
        for (String keyword : keywords) {
            if (value.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private String buildToolFallbackStep(TaskPlanResponse planResponse) {
        return "继续通过联网搜索补充：" + planResponse.goal();
    }

    private List<ExecutionScene> resolveBusinessScenes(List<String> recommendedSceneOrder, List<String> steps) {
        List<ExecutionScene> scenes = new ArrayList<>();
        if (recommendedSceneOrder == null || recommendedSceneOrder.isEmpty()) {
            scenes.add(new ExecutionScene("GENERAL", resolveStepDescription(steps, 0)));
            return scenes;
        }

        for (int index = 0; index < recommendedSceneOrder.size(); index++) {
            String scene = recommendedSceneOrder.get(index);
            String normalizedScene = scene == null ? "" : scene.trim().toUpperCase();
            if (normalizedScene.isBlank()
                    || "TASK_PLANNING".equals(normalizedScene)
                    || "DOCUMENT".equals(normalizedScene)
                    || "PDF".equals(normalizedScene)) {
                continue;
            }
            if (!networkToolsEnabled && "TOOL".equals(normalizedScene)) {
                continue;
            }
            scenes.add(new ExecutionScene(normalizedScene, resolveStepDescription(steps, index)));
            if (scenes.size() >= maxRounds) {
                break;
            }
        }

        if (scenes.isEmpty()) {
            scenes.add(new ExecutionScene("GENERAL", resolveStepDescription(steps, 0)));
        }
        return scenes;
    }

    private String resolveStepDescription(List<String> steps, int index) {
        if (steps == null || steps.isEmpty()) {
            return "执行步骤" + (index + 1);
        }
        if (index < steps.size()) {
            return steps.get(index);
        }
        return steps.get(steps.size() - 1);
    }

    private record ExecutionScene(String sceneType, String stepDescription) {
    }

    private record ExecutionContext(TaskPlanResponse planResponse,
                                    List<ExecutionScene> businessScenes,
                                    List<TaskExecutionStepResult> stepResults,
                                    List<String> materials,
                                    TaskExecutionResponse response) {
    }
}
