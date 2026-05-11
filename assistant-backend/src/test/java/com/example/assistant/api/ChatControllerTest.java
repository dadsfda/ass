package com.example.assistant.api;

import com.example.assistant.application.AssistantOrchestratorService;
import com.example.assistant.application.ChatApplicationService;
import com.example.assistant.application.ChatHistoryService;
import com.example.assistant.application.RagChatApplicationService;
import com.example.assistant.application.TaskExecutionApplicationService;
import com.example.assistant.application.TaskPlanningApplicationService;
import com.example.assistant.application.ToolChatApplicationService;
import com.example.assistant.domain.chat.ChatResponse;
import com.example.assistant.domain.chat.ChatStreamChunk;
import com.example.assistant.domain.chat.ChatStreamEvent;
import com.example.assistant.domain.chat.TaskExecutionResponse;
import com.example.assistant.domain.chat.TaskExecutionStepResult;
import com.example.assistant.domain.chat.TaskExecutionStreamEvent;
import com.example.assistant.domain.chat.TaskPlanResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import reactor.core.publisher.Flux;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ChatController.class)
class ChatControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ChatApplicationService chatApplicationService;

    @MockBean
    private RagChatApplicationService ragChatApplicationService;

    @MockBean
    private ToolChatApplicationService toolChatApplicationService;

    @MockBean
    private TaskPlanningApplicationService taskPlanningApplicationService;

    @MockBean
    private TaskExecutionApplicationService taskExecutionApplicationService;

    @MockBean
    private AssistantOrchestratorService assistantOrchestratorService;

    @MockBean
    private ChatHistoryService chatHistoryService;

    @Test
    void shouldRouteNormalChat() throws Exception {
        when(chatApplicationService.chat("你好", "c1")).thenReturn(new ChatResponse("c1", "你好"));

        mockMvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message":"你好","conversationId":"c1"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversationId").value("c1"))
                .andExpect(jsonPath("$.content").value("你好"));
    }

    @Test
    void shouldStreamNormalChat() throws Exception {
        when(chatApplicationService.streamChat("你好", "c1"))
                .thenReturn(new ChatStreamChunk("c1", Flux.just(
                        ChatStreamEvent.delta("你"),
                        ChatStreamEvent.delta("好")
                )));

        MvcResult result = mockMvc.perform(post("/api/chat/stream")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message":"你好","conversationId":"c1"}
                                """))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM))
                .andExpect(content().string(containsString("event:delta")))
                .andExpect(content().string(containsString("\"content\":\"你\"")))
                .andExpect(content().string(containsString("event:done")))
                .andExpect(content().string(containsString("\"conversationId\":\"c1\"")));
    }

    @Test
    void shouldRouteRagChat() throws Exception {
        when(ragChatApplicationService.chat("什么是RAG", "r1")).thenReturn(new ChatResponse("r1", "RAG"));

        mockMvc.perform(post("/api/chat/rag")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message":"什么是RAG","conversationId":"r1"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversationId").value("r1"))
                .andExpect(jsonPath("$.content").value("RAG"));
    }

    @Test
    void shouldRouteToolChat() throws Exception {
        when(toolChatApplicationService.chat("现在几点", "t1")).thenReturn(new ChatResponse("t1", "10:00"));

        mockMvc.perform(post("/api/chat/tool")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message":"现在几点","conversationId":"t1"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversationId").value("t1"))
                .andExpect(jsonPath("$.content").value("10:00"));
    }

    @Test
    void shouldReturnServiceUnavailableWhenDependencyFails() throws Exception {
        when(ragChatApplicationService.chat("知识库状态", "r2"))
                .thenThrow(new IllegalStateException("向量库暂不可用"));

        mockMvc.perform(post("/api/chat/rag")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message":"知识库状态","conversationId":"r2"}
                                """))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value("向量库暂不可用"));
    }

    @Test
    void shouldRouteDispatchChat() throws Exception {
        when(assistantOrchestratorService.chat("今天天气怎么样", "d1"))
                .thenReturn(new ChatResponse("d1", "工具回复"));

        mockMvc.perform(post("/api/chat/dispatch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message":"今天天气怎么样","conversationId":"d1"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversationId").value("d1"))
                .andExpect(jsonPath("$.content").value("工具回复"));
    }

    @Test
    void shouldStreamDispatchChat() throws Exception {
        when(assistantOrchestratorService.streamChat("今天天气怎么样", "d1"))
                .thenReturn(new ChatStreamChunk("d1", Flux.just(
                        ChatStreamEvent.plan("我将按以下步骤处理：先检索天气，再整理结果。"),
                        ChatStreamEvent.status("正在检索天气信息", "knowledge", "running"),
                        ChatStreamEvent.delta("武汉今天多云，最高气温 26 度。")
                )));

        MvcResult result = mockMvc.perform(post("/api/chat/dispatch/stream")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message":"今天天气怎么样","conversationId":"d1"}
                                """))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM))
                .andExpect(content().string(containsString("event:plan")))
                .andExpect(content().string(containsString("\"content\":\"我将按以下步骤处理：先检索天气，再整理结果。\"")))
                .andExpect(content().string(containsString("event:status")))
                .andExpect(content().string(containsString("\"status\":\"running\"")))
                .andExpect(content().string(containsString("event:delta")))
                .andExpect(content().string(containsString("\"content\":\"武汉今天多云，最高气温 26 度。\"")))
                .andExpect(content().string(containsString("event:done")))
                .andExpect(content().string(containsString("\"conversationId\":\"d1\"")));
    }

    @Test
    void shouldRouteTaskPlanningChat() throws Exception {
        when(taskPlanningApplicationService.plan("帮我做一个行业研究计划", "p1"))
                .thenReturn(new TaskPlanResponse(
                        "p1",
                        "行业研究",
                        "完成行业研究初稿",
                        List.of("收集资料", "整理要点", "输出报告"),
                        List.of("TASK_PLANNING", "TOOL", "RAG", "DOCUMENT"),
                        "REPORT"));

        mockMvc.perform(post("/api/chat/task-plan")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message":"帮我做一个行业研究计划","conversationId":"p1"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversationId").value("p1"))
                .andExpect(jsonPath("$.taskType").value("行业研究"))
                .andExpect(jsonPath("$.steps[0]").value("收集资料"))
                .andExpect(jsonPath("$.finalOutputType").value("REPORT"));
    }

    @Test
    void shouldRouteTaskExecutionChat() throws Exception {
        when(taskExecutionApplicationService.execute("帮我调研智能秘书产品并输出报告", "e1"))
                .thenReturn(new TaskExecutionResponse(
                        "e1",
                        "行业研究",
                        "完成智能秘书产品研究",
                        true,
                        List.of(
                                new TaskExecutionStepResult("TOOL", "搜索竞品信息", "SUCCESS", "找到3条竞品资料", null),
                                new TaskExecutionStepResult("RAG", "结合本地知识库补充背景", "SUCCESS", "补充了知识库观点", null),
                                new TaskExecutionStepResult("DOCUMENT", "生成研究报告", "SUCCESS", "生成文本版报告", null)
                        ),
                        "智能秘书行业研究报告",
                        "",
                        "任务已完成，共执行 3 步。"));

        mockMvc.perform(post("/api/chat/task-execute")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message":"帮我调研智能秘书产品并输出报告","conversationId":"e1"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversationId").value("e1"))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.steps[0].sceneType").value("TOOL"))
                .andExpect(jsonPath("$.finalDocument").value("智能秘书行业研究报告"));
    }

    @Test
    void shouldStreamTaskExecutionStatus() throws Exception {
        when(taskExecutionApplicationService.streamExecute("帮我调研智能秘书产品并输出报告", "e2"))
                .thenReturn(Flux.just(
                        TaskExecutionStreamEvent.status("task", "任务执行", "running", "任务执行开始", 0, 2),
                        TaskExecutionStreamEvent.status("tool", "WebSearch", "running", "WebSearch 调用中", 1, 2, "网页搜索", null, null),
                        TaskExecutionStreamEvent.status("tool", "WebSearch", "success", "WebSearch 已完成", 1, 2, "网页搜索", 120L, null),
                        TaskExecutionStreamEvent.done(new TaskExecutionResponse(
                                "e2",
                                "行业研究",
                                "完成智能秘书产品研究",
                                true,
                                List.of(
                                        new TaskExecutionStepResult("TOOL", "搜索竞品信息", "SUCCESS", "找到3条竞品资料", null)
                                ),
                                "智能秘书行业研究报告",
                                "",
                                "任务执行完成"
                        ))
                ));

        MvcResult result = mockMvc.perform(post("/api/chat/task-execute/stream")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message":"帮我调研智能秘书产品并输出报告","conversationId":"e2"}
                                """))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM))
                .andExpect(content().string(containsString("event:status")))
                .andExpect(content().string(containsString("\"name\":\"WebSearch\"")))
                .andExpect(content().string(containsString("\"toolName\":\"网页搜索\"")))
                .andExpect(content().string(containsString("\"durationMs\":120")))
                .andExpect(content().string(containsString("\"message\":\"WebSearch 调用中\"")))
                .andExpect(content().string(containsString("event:done")))
                .andExpect(content().string(containsString("\"summary\":\"任务执行完成\"")));
    }
}
