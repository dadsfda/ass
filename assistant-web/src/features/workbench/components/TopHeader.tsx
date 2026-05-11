import styles from "./TopHeader.module.css";
import type { WorkbenchMode } from "../types";

const modeLabels: Record<WorkbenchMode, string> = {
  dispatch: "统一调度",
  chat: "普通对话",
  rag: "知识库问答",
  tool: "工具调用"
};

export function TopHeader({ currentMode }: { currentMode: WorkbenchMode }) {
  return (
    <header className={styles.header}>
      <div className={styles.copy}>
        <p className={styles.kicker}>主秘书 + 场景秘书</p>
        <h1>智能秘书工作台</h1>
        <p className={styles.subtitle}>
          不是普通聊天机器人，而是能够围绕真实任务完成检索、规划、执行与交付的任务型智能助手。
        </p>
      </div>
      <div className={styles.meta}>
        <div className={styles.statusCard}>
          <span className={styles.label}>后端状态</span>
          <strong>assistant-backend / 8080</strong>
          <span className={styles.pill}>当前模式：{modeLabels[currentMode]}</span>
        </div>
      </div>
    </header>
  );
}
