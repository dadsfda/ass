import styles from "./StatusBanner.module.css";
import type { WorkbenchMode } from "../types";

const SCENE_LABELS: Record<WorkbenchMode, string> = {
  dispatch: "智能对话",
  chat: "普通对话",
  rag: "知识问答",
  tool: "工具调用"
};

export function StatusBanner(props: {
  connectionStatus: string;
  activeScene: WorkbenchMode;
  latestStatusMessage: string;
  errorMessage: string;
  isSubmitting: boolean;
}) {
  const statusText = props.errorMessage
    ? `请求失败：${props.errorMessage}`
    : props.isSubmitting
      ? "请求发送中"
      : props.latestStatusMessage;

  return (
    <section className={styles.panel}>
      <div className={styles.row}>
        <span>后端状态</span>
        <strong>{props.connectionStatus}</strong>
      </div>
      <div className={styles.row}>
        <span>当前场景</span>
        <strong>{SCENE_LABELS[props.activeScene]}</strong>
      </div>
      <p className={props.errorMessage ? styles.error : styles.normal}>{statusText}</p>
    </section>
  );
}
