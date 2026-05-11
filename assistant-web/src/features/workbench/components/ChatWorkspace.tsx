import styles from "./ChatWorkspace.module.css";
import type { ReactNode } from "react";

export function ChatWorkspace({
  secretaryPanel,
  conversationContent,
  composer
}: {
  secretaryPanel: ReactNode;
  conversationContent: ReactNode;
  composer: ReactNode;
}) {
  return (
    <section className={styles.workspace}>
      <div className={styles.secretaryColumn}>{secretaryPanel}</div>
      <div className={styles.chatColumn}>
        <div className={styles.conversationScroll} data-testid="chat-scroll-region">
          {conversationContent}
        </div>
        <div className={styles.composerDock} data-testid="composer-dock">
          {composer}
        </div>
      </div>
    </section>
  );
}
