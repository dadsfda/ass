import styles from "./DocumentPreviewPanel.module.css";
import type { TaskExecutionResult } from "../types";

export function DocumentPreviewPanel(props: {
  taskExecution: TaskExecutionResult | null;
}) {
  return (
    <section className={styles.panel}>
      <h2>最终文档</h2>
      {props.taskExecution ? (
        <>
          <pre className={styles.document}>{props.taskExecution.finalDocument || "暂无文档正文"}</pre>
          <div className={styles.pdfRow}>
            <span>PDF 输出</span>
            <code>{props.taskExecution.pdfPath || "尚未生成 PDF"}</code>
          </div>
        </>
      ) : (
        <>
          <p className={styles.empty}>等待任务执行结果</p>
          <div className={styles.pdfRow}>
            <span>PDF 输出</span>
            <code>尚未生成 PDF</code>
          </div>
        </>
      )}
    </section>
  );
}
