import styles from "./OutputPreviewPanel.module.css";
import type { OutputPreview } from "../types";

export function OutputPreviewPanel({
  preview,
  errorMessage
}: {
  preview: OutputPreview | null;
  errorMessage: string;
}) {
  return (
    <section className={styles.panel}>
      <header className={styles.header}>
        <h3>输出预览</h3>
        <button type="button">查看</button>
      </header>

      {preview ? (
        <div className={styles.card}>
          <strong>{preview.title}</strong>
          <p>{preview.summary}</p>
          <div className={styles.meta}>
            <span>{preview.pdfPath || "已返回结果内容"}</span>
            <span>{preview.status === "ready" ? "已就绪" : "生成中"}</span>
          </div>
        </div>
      ) : (
        <div className={styles.card}>
          <strong>等待输出</strong>
          <p>完成任务执行后，这里会展示摘要、结果内容，以及在需要时展示 PDF 路径。</p>
        </div>
      )}

      {errorMessage ? <p className={styles.error}>当前请求失败：{errorMessage}</p> : null}
    </section>
  );
}
