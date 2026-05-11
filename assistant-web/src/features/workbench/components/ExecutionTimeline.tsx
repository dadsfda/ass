import styles from "./ExecutionTimeline.module.css";
import type { TaskExecutionResult } from "../types";

export function ExecutionTimeline(props: {
  taskExecution: TaskExecutionResult | null;
}) {
  return (
    <section className={styles.panel}>
      <h2>执行时间线</h2>
      {props.taskExecution ? (
        <ol className={styles.timeline}>
          {props.taskExecution.steps.map((step: TaskExecutionResult["steps"][number]) => (
            <li key={`${step.sceneType}-${step.stepDescription}`}>
              <div className={styles.badge}>{step.sceneType}</div>
              <div>
                <strong>{step.stepDescription}</strong>
                <p>{step.output || step.errorMessage || "暂无输出"}</p>
              </div>
            </li>
          ))}
        </ol>
      ) : (
        <p className={styles.empty}>等待任务执行结果</p>
      )}
    </section>
  );
}
