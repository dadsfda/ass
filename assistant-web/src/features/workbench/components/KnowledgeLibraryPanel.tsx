import type { KnowledgeLibraryItem } from "../types";
import styles from "./KnowledgeLibraryPanel.module.css";

export function KnowledgeLibraryPanel({ items }: { items: KnowledgeLibraryItem[] }) {
  return (
    <section className={styles.panel}>
      <header className={styles.header}>
        <h3>知识库</h3>
      </header>
      <div className={styles.list}>
        {items.map((item) => (
          <article key={item.id} className={styles.item}>
            <div>
              <strong>{item.name}</strong>
              <p>{item.countLabel}</p>
            </div>
          </article>
        ))}
      </div>
    </section>
  );
}
