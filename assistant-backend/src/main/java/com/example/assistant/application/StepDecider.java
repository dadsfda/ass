package com.example.assistant.application;

import com.example.assistant.domain.chat.ActionDecision;
import com.example.assistant.domain.chat.ActionType;
import com.example.assistant.domain.chat.ExecutionStepContext;
import com.example.assistant.domain.chat.Observation;
import com.example.assistant.domain.chat.ObservationStatus;
import org.springframework.stereotype.Component;

@Component
public class StepDecider {

    public ActionDecision decide(ExecutionStepContext context, String taskGoal) {
        if (context.completed() || context.currentRound() > context.maxRounds()) {
            return finalizeStep(context, "达到步骤上限");
        }

        Observation latestObservation = context.latestObservation();
        if (latestObservation == null) {
            return new ActionDecision(
                    context.currentRound(),
                    resolveInitialAction(context.preferredAction(), context.stepGoal(), taskGoal),
                    context.stepGoal(),
                    "按步骤目标选择首轮动作"
            );
        }

        if (latestObservation.actionType() == ActionType.GENERAL
                && latestObservation.status() == ObservationStatus.SUCCESS) {
            return finalizeStep(context, "通用整理已完成");
        }

        if (latestObservation.status() == ObservationStatus.EMPTY) {
            if (latestObservation.actionType() == ActionType.RAG && needsRealtimeInformation(taskGoal, context.stepGoal())) {
                return new ActionDecision(context.currentRound(), ActionType.TOOL, context.stepGoal(), "RAG 无结果，改用 TOOL");
            }
            return finalizeStep(context, "无更多可用观察结果");
        }

        if (latestObservation.status() == ObservationStatus.FAILED) {
            return finalizeStep(context, "动作失败且无可替代方案");
        }

        return finalizeStep(context, "观察结果已足够");
    }

    private ActionDecision finalizeStep(ExecutionStepContext context, String reason) {
        return new ActionDecision(context.currentRound(), ActionType.FINAL_STEP, "", reason);
    }

    private ActionType resolveInitialAction(String preferredAction, String stepGoal, String taskGoal) {
        String preferred = preferredAction == null ? "" : preferredAction.trim().toUpperCase();
        if ("RAG".equals(preferred) || "TOOL".equals(preferred) || "GENERAL".equals(preferred)) {
            return ActionType.valueOf(preferred);
        }
        if (containsAny(stepGoal, "整理", "归纳", "总结", "润色")) {
            return ActionType.GENERAL;
        }
        if (needsRealtimeInformation(taskGoal, stepGoal)) {
            return ActionType.TOOL;
        }
        if (containsAny(taskGoal, "知识库", "文档", "资料", "上传")) {
            return ActionType.RAG;
        }
        return ActionType.GENERAL;
    }

    private boolean needsRealtimeInformation(String taskGoal, String stepGoal) {
        String combined = ((taskGoal == null ? "" : taskGoal) + " " + (stepGoal == null ? "" : stepGoal)).toLowerCase();
        return containsAny(combined,
                "最新", "实时", "目前", "现在", "今天", "官网", "网页",
                "旅游", "景点", "开放时间", "门票", "交通方式", "游览建议", "攻略",
                "新闻", "价格", "票价", "预约", "天气");
    }

    private boolean containsAny(String value, String... keywords) {
        for (String keyword : keywords) {
            if (value.contains(keyword)) {
                return true;
            }
        }
        return false;
    }
}
