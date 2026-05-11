import styles from "./SecretaryList.module.css";
import type { SecretaryItem } from "../types";

export function SecretaryList({
  items,
  selected,
  onSelect
}: {
  items: SecretaryItem[];
  selected: string;
  onSelect: (name: string) => void;
}) {
  return (
    <section className={styles.panel}>
      <header className={styles.header}>
        <h3>场景秘书</h3>
        <button type="button">+ 新建</button>
      </header>
      <div className={styles.list}>
        {items.map((item) => (
          <button
            key={item.name}
            type="button"
            className={`${styles.item} ${
              selected === item.name ? styles.itemActive : ""
            }`}
            onClick={() => onSelect(item.name)}
          >
            <div className={styles.badge}>{item.badge}</div>
            <div>
              <strong>{item.name}</strong>
              <p>{item.description}</p>
            </div>
          </button>
        ))}
      </div>
    </section>
  );
}
