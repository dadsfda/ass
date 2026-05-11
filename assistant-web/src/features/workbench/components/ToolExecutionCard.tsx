import styles from "./ToolExecutionCard.module.css";
import type { ToolStatusItem } from "../types";

function statusLabel(status: ToolStatusItem["status"]) {
  return {
    idle: "待命",
    pending: "等待中",
    running: "调用中",
    success: "已完成",
    failed: "失败"
  }[status];
}

export function ToolExecutionCard({
  items,
  isSubmitting
}: {
  items: ToolStatusItem[];
  isSubmitting: boolean;
}) {
  return (
    <section className={styles.panel}>
      <header className={styles.header}>
        <div>
          <h3>工具执行状态</h3>
          <p>只有进入复杂任务执行时，系统才会在这里实时展示阶段状态。</p>
        </div>
        <button type="button">查看详细执行日志</button>
      </header>

      <div className={styles.tabs}>
        {["理解需求", "检索信息", "调用工具", "组织结果", "生成交付物"].map((item) => (
          <span key={item} className={styles.tab}>
            {item}
          </span>
        ))}
      </div>

      <div className={styles.card}>
        <div className={styles.cardHeader}>
          <strong>当前任务执行状态</strong>
          <span>{isSubmitting ? "执行中..." : "等待新任务"}</span>
        </div>
        <div className={styles.list}>
          {items.length ? (
            items.map((item) => (
              <article key={item.name} className={styles.item}>
                <div>
                  <strong>{item.name}</strong>
                  <p>
                    {item.executor} · {item.description}
                  </p>
                </div>
                <span className={`${styles.status} ${styles[item.status]}`}>
                  {statusLabel(item.status)}
                </span>
              </article>
            ))
          ) : (
            <article className={styles.item}>
              <div>
                <strong>等待任务启动</strong>
                <p>任务开始后，这里会实时显示 WebSearch、知识检索、文档生成等阶段。</p>
              </div>
              <span className={`${styles.status} ${styles.idle}`}>待命</span>
            </article>
          )}
        </div>
      </div>
    </section>
  );
}
