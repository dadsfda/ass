import styles from "./TaskFlowHeader.module.css";
import type { TaskFlowStep } from "../types";

export function TaskFlowHeader({ steps }: { steps: TaskFlowStep[] }) {
  const activeStep = steps.find((step) => step.status === "active");
  const completedCount = steps.filter((step) => step.status === "success").length;
  const summaryLabel = activeStep
    ? `正在${activeStep.label}`
    : completedCount === steps.length
      ? "任务已完成"
      : "等待新的任务";

  return (
    <section className={styles.wrapper} aria-label="任务流程">
      <div className={styles.summaryBar} aria-live="polite">
        <span className={styles.summaryLabel}>当前步骤</span>
        <strong className={styles.summaryValue}>{summaryLabel}</strong>
        <span className={styles.summaryMeta}>已完成 {completedCount}/{steps.length}</span>
      </div>

      <div className={styles.flow}>
        {steps.map((step) => (
          <article
            key={step.id}
            aria-current={step.status === "active" ? "step" : undefined}
            className={`${styles.step} ${
              step.status === "success"
                ? styles.success
                : step.status === "active"
                  ? styles.active
                  : styles.idle
            }`}
          >
            <span className={styles.dot} />
            <strong>{step.label}</strong>
          </article>
        ))}
      </div>
    </section>
  );
}
