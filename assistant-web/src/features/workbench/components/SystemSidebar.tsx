import styles from "./SystemSidebar.module.css";
import type { NavItem, WorkbenchMode } from "../types";

const NAV_ITEMS: NavItem[] = [
  { label: "智能对话", mode: "dispatch", icon: "◉" },
  { label: "知识中心", mode: "rag", icon: "◌" },
  { label: "场景秘书", mode: "chat", icon: "◎" },
  { label: "工具中心", mode: "tool", icon: "✦" }
];

export function SystemSidebar({
  currentMode,
  onChangeMode
}: {
  currentMode: WorkbenchMode;
  onChangeMode: (mode: WorkbenchMode) => void;
}) {
  return (
    <aside className={styles.sidebar}>
      <div className={styles.brand}>
        <div className={styles.logo}>A</div>
        <div>
          <h1>AI 智能秘书系统</h1>
          <p>你的任务型智能助手</p>
        </div>
      </div>

      <nav className={styles.nav} aria-label="系统导航">
        {NAV_ITEMS.map((item) => (
          <button
            key={item.label}
            type="button"
            className={`${styles.navItem} ${
              currentMode === item.mode ? styles.navItemActive : ""
            }`}
            onClick={() => onChangeMode(item.mode)}
          >
            <span className={styles.navIcon}>{item.icon}</span>
            <span>{item.label}</span>
          </button>
        ))}
      </nav>

      <div className={styles.bottom}>
        <section className={styles.userCard}>
          <div className={styles.avatar}>张</div>
          <div>
            <strong>张明</strong>
            <p>在线</p>
          </div>
        </section>

        <section className={styles.statusCard}>
          <h2>系统状态</h2>
          <dl>
            <div>
              <dt>模型</dt>
              <dd>GPT-4o-latest</dd>
            </div>
            <div>
              <dt>向量库</dt>
              <dd>正常</dd>
            </div>
            <div>
              <dt>MCP 服务</dt>
              <dd>12 / 12 正常</dd>
            </div>
            <div>
              <dt>系统版本</dt>
              <dd>v1.0.0</dd>
            </div>
          </dl>
        </section>
      </div>
    </aside>
  );
}
