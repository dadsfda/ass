import styles from "./QuickActions.module.css";

const presets = [
  "请概括一下当前智能秘书系统的主要能力",
  "基于知识库总结项目目标和架构亮点",
  "帮我规划一个关于 AI 智能秘书产品的调研任务",
  "调研智能秘书产品并生成 PDF 报告"
];

export function QuickActions(props: { onPick: (value: string) => void }) {
  return (
    <div className={styles.panel}>
      <div className={styles.heading}>
        <h3>预设任务</h3>
        <p>快速进入演示路径，减少现场输入成本。</p>
      </div>
      <div className={styles.list}>
        {presets.map((preset) => (
          <button key={preset} type="button" onClick={() => props.onPick(preset)}>
            {preset}
          </button>
        ))}
      </div>
    </div>
  );
}
