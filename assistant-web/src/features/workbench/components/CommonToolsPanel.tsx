import type { ToolStatusItem } from "../types";
import styles from "./CommonToolsPanel.module.css";

const statusLabel: Record<ToolStatusItem["status"], string> = {
  pending: "待开始",
  running: "进行中",
  success: "已完成",
  idle: "待调用",
  failed: "失败"
};

export function CommonToolsPanel({ items }: { items: ToolStatusItem[] }) {
  return (
    <section className={styles.panel}>
      <header className={styles.header}>
        <h3>工具状态</h3>
      </header>
      <div className={styles.grid}>
        {items.map((item) => (
          <article key={`${item.name}-${item.executor}`} className={`${styles.card} ${styles[item.status]}`}>
            <div className={styles.icon}>{item.name.slice(0, 1)}</div>
            <strong>{item.name}</strong>
            <span className={styles.statusText}>{statusLabel[item.status]}</span>
            {item.durationMs != null ? <span className={styles.meta}>{item.durationMs}ms</span> : null}
            {item.errorMessage ? <p className={styles.error}>{item.errorMessage}</p> : null}
          </article>
        ))}
      </div>
    </section>
  );
}
