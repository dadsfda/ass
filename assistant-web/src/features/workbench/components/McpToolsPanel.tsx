import styles from "./McpToolsPanel.module.css";
import type { ToolStatusItem } from "../types";

export function McpToolsPanel({ items }: { items: ToolStatusItem[] }) {
  return (
    <section className={styles.panel}>
      <header className={styles.header}>
        <h3>可用工具（MCP）</h3>
        <button type="button">更多</button>
      </header>

      <div className={styles.grid}>
        {items.map((item) => (
          <article key={item.name} className={styles.card}>
            <div className={styles.icon}>
              {item.executor.split(":")[1]?.trim()?.charAt(0) || "M"}
            </div>
            <strong>{item.name}</strong>
            <p>{item.executor}</p>
          </article>
        ))}
      </div>
    </section>
  );
}
