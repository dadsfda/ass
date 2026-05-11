import styles from "./ModeSidebar.module.css";
import type { WorkbenchMode } from "../types";

const modeItems: Array<{ mode: WorkbenchMode; label: string; desc: string }> = [
  { mode: "dispatch", label: "统一调度", desc: "交给主秘书自动选择场景秘书" },
  { mode: "chat", label: "普通对话", desc: "做自然问答、润色与总结" },
  { mode: "rag", label: "知识库问答", desc: "优先依据知识库回答项目问题" },
  { mode: "tool", label: "工具调用", desc: "处理实时问题、联网检索与工具结果" }
];

export function ModeSidebar(props: {
  currentMode: WorkbenchMode;
  onChangeMode: (mode: WorkbenchMode) => void;
}) {
  return (
    <aside className={styles.sidebar}>
      <div className={styles.intro}>
        <h2>能力导航</h2>
        <p>
          左侧选择调用方式，中间发起任务，右侧查看主秘书路由、规划结果、执行时间线与最终交付物。
        </p>
      </div>

      <div className={styles.modeList}>
        {modeItems.map((item) => (
          <button
            key={item.mode}
            type="button"
            aria-label={item.label}
            className={item.mode === props.currentMode ? styles.activeMode : styles.modeButton}
            onClick={() => props.onChangeMode(item.mode)}
          >
            <strong>{item.label}</strong>
            <span>{item.desc}</span>
          </button>
        ))}
      </div>
    </aside>
  );
}
