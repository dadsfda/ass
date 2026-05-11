import type {
  KnowledgeLibraryItem,
  RecentFileItem,
  TaskPlanListItem,
  ToolStatusItem
} from "../types";
import styles from "./RightRail.module.css";
import { CommonToolsPanel } from "./CommonToolsPanel";
import { KnowledgeLibraryPanel } from "./KnowledgeLibraryPanel";
import { RecentFilesPanel } from "./RecentFilesPanel";
import { TaskPlanPanel } from "./TaskPlanPanel";

export function RightRail({
  taskPlans,
  commonTools,
  knowledgeLibraries,
  recentFiles,
  onDeleteDocument
}: {
  taskPlans: TaskPlanListItem[];
  commonTools: ToolStatusItem[];
  knowledgeLibraries: KnowledgeLibraryItem[];
  recentFiles: RecentFileItem[];
  onDeleteDocument?: (documentId: string) => void;
}) {
  return (
    <aside className={styles.rail}>
      <TaskPlanPanel items={taskPlans} />
      <CommonToolsPanel items={commonTools} />
      <KnowledgeLibraryPanel items={knowledgeLibraries} />
      <RecentFilesPanel items={recentFiles} onDeleteDocument={onDeleteDocument} />
    </aside>
  );
}
