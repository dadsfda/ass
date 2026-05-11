import styles from "./SecretarySidebar.module.css";
import type { ChatSessionSummary, SecretaryItem } from "../types";

export function SecretarySidebar({
  secretaries,
  chatSessions,
  activeConversationId,
  selectedSecretary,
  onSelectSecretary,
  onNewSession,
  onOpenSession,
  onDeleteSession
}: {
  secretaries: SecretaryItem[];
  chatSessions: ChatSessionSummary[];
  activeConversationId: string;
  selectedSecretary: string;
  onSelectSecretary: (name: string) => void;
  onNewSession: () => void;
  onOpenSession: (sessionId: string) => void;
  onDeleteSession: (sessionId: string) => void;
}) {
  return (
    <aside className={styles.sidebar}>
      <header className={styles.brand}>
        <div className={styles.logo}>A</div>
        <div>
          <h1>AI 智能秘书</h1>
          <p>你的任务型智能助手</p>
        </div>
      </header>

      <nav className={styles.secretaryList} aria-label="秘书列表">
        {secretaries.map((item) => {
          const isActive = item.name === selectedSecretary;

          return (
            <button
              key={item.name}
              type="button"
              className={isActive ? styles.active : styles.item}
              onClick={() => onSelectSecretary(item.name)}
            >
              <span className={styles.icon}>{item.icon ?? item.name.slice(0, 1)}</span>
              <span className={styles.copy}>
                <strong>{item.name}</strong>
                <small>{item.description}</small>
              </span>
            </button>
          );
        })}
      </nav>

      <section className={styles.sessions}>
        <div className={styles.sectionHeader}>
          <h2>最近会话</h2>
          <button type="button" className={styles.newSession} onClick={onNewSession}>
            <span aria-hidden="true">＋</span>
            新建
          </button>
        </div>
        <div className={styles.sessionList}>
          {chatSessions.length === 0 ? (
            <p className={styles.empty}>暂无历史会话</p>
          ) : (
            chatSessions.slice(0, 8).map((session) => {
              const isActive = session.id === activeConversationId;
              return (
                <div key={session.id} className={isActive ? styles.activeSession : styles.sessionItem}>
                  <button type="button" onClick={() => onOpenSession(session.id)}>
                    {session.title}
                  </button>
                  <button
                    type="button"
                    className={styles.deleteSession}
                    aria-label={`删除会话 ${session.title}`}
                    onClick={() => onDeleteSession(session.id)}
                  >
                    ×
                  </button>
                </div>
              );
            })
          )}
        </div>
      </section>

      <footer className={styles.profile}>
        <div className={styles.avatar}>张</div>
        <div>
          <strong>张明</strong>
          <p>产品经理</p>
        </div>
      </footer>
    </aside>
  );
}
