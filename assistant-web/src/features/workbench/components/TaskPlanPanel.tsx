import styles from "./TaskPlanPanel.module.css";
import type { TaskPlanListItem } from "../types";

export function TaskPlanPanel({
  items
}: {
  items: TaskPlanListItem[];
}) {
  return (
    <section className={styles.panel}>
      <header className={styles.header}>
        <h3>任务计划</h3>
      </header>

      <div className={styles.list}>
        {items.map((item) => (
          <article key={item.id} className={styles.item}>
            <div
              className={`${styles.dot} ${
                item.status === "success"
                  ? styles.done
                  : item.status === "running"
                    ? styles.active
                    : item.status === "failed"
                      ? styles.failed
                      : styles.todo
              }`}
            />
            <div>
              <strong>{item.name}</strong>
              <p>{item.timeLabel}</p>
            </div>
          </article>
        ))}
      </div>
    </section>
  );
}
