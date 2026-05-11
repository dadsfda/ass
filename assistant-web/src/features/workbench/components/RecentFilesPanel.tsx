import type { RecentFileItem } from "../types";
import styles from "./RecentFilesPanel.module.css";

const TYPE_LABELS: Record<RecentFileItem["type"], string> = {
  doc: "DOC",
  sheet: "XLS",
  pdf: "PDF",
  md: "MD",
  txt: "TXT"
};

export function RecentFilesPanel({
  items,
  onDeleteDocument
}: {
  items: RecentFileItem[];
  onDeleteDocument?: (documentId: string) => void;
}) {
  return (
    <section className={styles.panel}>
      <header className={styles.header}>
        <h3>最近文件</h3>
      </header>
      <div className={styles.list}>
        {items.map((item) => (
          <article key={item.id} className={styles.item}>
            <span className={styles.type}>{TYPE_LABELS[item.type]}</span>
            <div className={styles.copy}>
              <strong>{item.name}</strong>
              <p>{item.updatedAt}</p>
            </div>
            {item.canDelete ? (
              <button
                type="button"
                className={styles.deleteButton}
                aria-label={`删除 ${item.name}`}
                onClick={() => onDeleteDocument?.(item.id)}
              >
                删除
              </button>
            ) : null}
          </article>
        ))}
      </div>
    </section>
  );
}
