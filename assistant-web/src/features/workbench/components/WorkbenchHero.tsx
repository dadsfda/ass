import styles from "./WorkbenchHero.module.css";
import type { SecretaryItem } from "../types";

export function WorkbenchHero({ secretary }: { secretary: SecretaryItem | undefined }) {
  return (
    <section className={styles.hero}>
      <p className={styles.greeting}>上午好，张明</p>
      <h2>当前由 {secretary?.name ?? "通用秘书"} 为你协作处理任务</h2>
      <p className={styles.description}>
        你可以直接提出需求，秘书会帮你理解任务、推进流程并沉淀结果。
      </p>
    </section>
  );
}
