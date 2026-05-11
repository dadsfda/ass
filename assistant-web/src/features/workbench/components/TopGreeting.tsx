import styles from "./TopGreeting.module.css";

export function TopGreeting() {
  return (
    <header className={styles.header}>
      <div>
        <p className={styles.greeting}>
          上午好，张明
          <span className={styles.wave}> 👋</span>
        </p>
        <h2>我可以帮你理解需求、检索信息并返回结果。</h2>
      </div>
      <div className={styles.actions}>
        <button type="button" className={styles.primary}>
          GPT-4o-latest
        </button>
        <button type="button" className={styles.secondary}>
          实时同步
        </button>
      </div>
    </header>
  );
}
