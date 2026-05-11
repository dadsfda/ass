import styles from "./CapabilityCards.module.css";
import type { CapabilityItem } from "../types";

const ITEMS: CapabilityItem[] = [
  { title: "智能理解", description: "理解你的意图与需求", icon: "◫" },
  { title: "信息检索", description: "全域知识检索与增强", icon: "⊙" },
  { title: "工具调用", description: "调用工具解决问题", icon: "✚" },
  { title: "组织结果", description: "整理分析结构化输出", icon: "▦" },
  { title: "生成交付物", description: "生成报告、文档与表格", icon: "▤" }
];

export function CapabilityCards() {
  return (
    <section className={styles.row}>
      {ITEMS.map((item) => (
        <article key={item.title} className={styles.card}>
          <div className={styles.icon}>{item.icon}</div>
          <div>
            <strong>{item.title}</strong>
            <p>{item.description}</p>
          </div>
        </article>
      ))}
    </section>
  );
}
