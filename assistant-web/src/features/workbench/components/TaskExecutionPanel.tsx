import styles from "./TaskExecutionPanel.module.css";
import type { TaskExecutionResult, ToolStatusItem } from "../types";

function summarize(text: string) {
  const compact = text.replace(/\s+/g, " ").trim();
  if (!compact) {
    return "等待状态更新";
  }

  return compact.length <= 18 ? compact : `${compact.slice(0, 18)}...`;
}

function actionText(item: ToolStatusItem) {
  return `${item.name} ${
    item.status === "running"
      ? "调用中"
      : item.status === "pending"
        ? "等待中"
        : item.status === "failed"
          ? "失败"
          : "已完成"
  }`;
}

function phaseText(item: ToolStatusItem | undefined, taskExecution: TaskExecutionResult | null, isSubmitting: boolean) {
  if (taskExecution) {
    if (taskExecution.success) {
      if (taskExecution.pdfPath) {
        return "PDF 已导出";
      }
      if (taskExecution.finalDocument) {
        return "内容已生成";
      }
      return "已返回结果";
    }
    return "执行失败";
  }

  if (!item) {
    return isSubmitting ? "正在执行" : "待开始";
  }

  if (item.status === "running" || item.status === "pending") {
    return item.executor === "TOOL"
      ? "正在检索"
      : item.executor === "RAG"
        ? "正在整理"
        : "正在执行";
  }

  return isSubmitting ? "正在执行" : "待开始";
}

export function TaskExecutionPanel({
  items,
  isSubmitting,
  taskExecution
}: {
  items: ToolStatusItem[];
  isSubmitting: boolean;
  taskExecution: TaskExecutionResult | null;
}) {
  const currentItem =
    [...items].reverse().find((item) => item.status === "running") ??
    [...items].reverse().find((item) => item.status === "pending");
  const recentItems = [...items]
    .reverse()
    .filter((item) => item !== currentItem && item.status !== "idle")
    .slice(0, 2);

  const heading = taskExecution?.goal
    || (currentItem ? "正在处理当前任务" : isSubmitting ? "正在准备执行任务" : "等待新的执行任务");
  const mainAction = currentItem
    ? actionText(currentItem)
    : phaseText(undefined, taskExecution, isSubmitting);
  const mainPhase = phaseText(currentItem, taskExecution, isSubmitting);

  return (
    <section className={styles.panel}>
      <header className={styles.header}>
        <div>
          <h3>任务执行状态</h3>
          <p>{heading}</p>
        </div>
        <span
          className={`${styles.badge} ${
            taskExecution?.success === false
              ? styles.failed
              : currentItem
                ? styles.running
                : taskExecution
                  ? styles.success
                  : styles.idle
          }`}
        >
          {mainPhase}
        </span>
      </header>

      <div className={styles.primaryCard}>
        <strong>{mainAction}</strong>
        <p>{currentItem ? summarize(currentItem.description) : "任务开始后，这里会实时提示当前动作。"}</p>
      </div>

      {recentItems.length ? (
        <div className={styles.recent}>
          <span className={styles.caption}>最近状态</span>
          <div className={styles.recentList}>
            {recentItems.map((item) => (
              <article key={`${item.name}-${item.status}`} className={styles.recentItem}>
                <span className={styles.recentText}>{actionText(item)}</span>
                <span className={`${styles.dot} ${styles[item.status]}`} />
              </article>
            ))}
          </div>
        </div>
      ) : null}
    </section>
  );
}
