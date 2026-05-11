import styles from "./KnowledgeSourcesPanel.module.css";
import type { KnowledgeSourceItem } from "../types";

export function KnowledgeSourcesPanel({
  items
}: {
  items: KnowledgeSourceItem[];
}) {
  return (
    <section className={styles.panel}>
      <header className={styles.header}>
        <h3>知识来源</h3>
        <button type="button">更多来源</button>
      </header>

      <div className={styles.list}>
        {items.map((item) => (
          <article key={item.title} className={styles.item}>
            <div>
              <strong>{item.title}</strong>
              <p>{item.type}</p>
            </div>
            <span>相关度 {item.relevance}</span>
          </article>
        ))}
      </div>
    </section>
  );
}
