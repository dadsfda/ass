import { useEffect, type CSSProperties } from "react";
import styles from "./AssistantWorkbenchPage.module.css";
import { useWorkbenchState } from "./useWorkbenchState";
import { Composer } from "./components/Composer";
import { MessageList } from "./components/MessageList";
import { RightRail } from "./components/RightRail";
import { SecretarySidebar } from "./components/SecretarySidebar";
import { TaskFlowHeader } from "./components/TaskFlowHeader";
import { WorkbenchHero } from "./components/WorkbenchHero";
import { CHATGPT_TEXT_SCALE } from "./uiTokens";

export const WORKBENCH_LAYOUT_COLUMNS = {
  left: 220,
  right: 256
} as const;

export function AssistantWorkbenchPage() {
  const state = useWorkbenchState();
  const showHero = state.messages.length === 0;
  const selectedSecretary = state.secretaries.find(
    (item) => item.name === state.selectedSecretary
  );

  useEffect(() => {
    void state.loadDocuments();
    void state.loadSessions();
  }, []);

  return (
    <main
      className={styles.page}
      style={
        {
          "--layout-left-column": `${WORKBENCH_LAYOUT_COLUMNS.left}px`,
          "--layout-right-column": `${WORKBENCH_LAYOUT_COLUMNS.right}px`,
          "--chat-text-size": `${CHATGPT_TEXT_SCALE.message}px`,
          "--chat-meta-size": `${CHATGPT_TEXT_SCALE.meta}px`,
          "--chat-composer-size": `${CHATGPT_TEXT_SCALE.composer}px`,
          "--chat-label-size": `${CHATGPT_TEXT_SCALE.label}px`
        } as CSSProperties
      }
    >
      <SecretarySidebar
        secretaries={state.secretaries}
        chatSessions={state.chatSessions}
        activeConversationId={state.conversationId}
        selectedSecretary={state.selectedSecretary}
        onSelectSecretary={state.setSelectedSecretary}
        onNewSession={state.clearConversation}
        onOpenSession={state.openSession}
        onDeleteSession={state.deleteSession}
      />

      <section
        className={`${styles.mainColumn} ${showHero ? "" : styles.mainColumnCompact}`.trim()}
      >
        {showHero ? <WorkbenchHero secretary={selectedSecretary} /> : null}
        <TaskFlowHeader steps={state.taskFlowSteps} />

        <section className={styles.chatShell}>
          <div className={styles.chatScroller} data-testid="chat-scroll-region">
            <MessageList messages={state.messages} />
          </div>

          <div className={styles.composerDock} data-testid="composer-dock">
            <Composer
              currentMode={state.currentMode}
              isSubmitting={state.isSubmitting}
              onChangeMode={state.setCurrentMode}
              onSubmit={state.submit}
              onUploadDocument={state.uploadDocument}
              onClear={state.clearConversation}
            />
            <div className={styles.quickPrompts}>
              {state.recommendedPrompts.map((item) => (
                <button
                  key={item}
                  type="button"
                  className={styles.quickPrompt}
                  disabled={state.isSubmitting}
                  onClick={() => void state.submit(item, state.currentMode)}
                >
                  {item}
                </button>
              ))}
            </div>
          </div>
        </section>
      </section>

      <RightRail
        taskPlans={state.taskPlans}
        commonTools={state.toolStatuses}
        knowledgeLibraries={state.knowledgeLibraries}
        recentFiles={state.recentFiles}
        onDeleteDocument={state.deleteDocument}
      />
    </main>
  );
}
