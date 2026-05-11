import { useState } from "react";
import type { ChangeEvent, KeyboardEvent } from "react";
import styles from "./Composer.module.css";
import type { WorkbenchMode } from "../types";

const MODE_LABELS: Array<[WorkbenchMode, string]> = [["dispatch", "主秘书"]];
export const COMPOSER_ROWS = 3;

export function Composer({
  currentMode,
  isSubmitting,
  onChangeMode,
  onSubmit,
  onUploadDocument,
  onClear
}: {
  currentMode: WorkbenchMode;
  isSubmitting: boolean;
  onChangeMode: (mode: WorkbenchMode) => void;
  onSubmit: (message: string, mode: WorkbenchMode) => Promise<void>;
  onUploadDocument: (file: File) => Promise<void>;
  onClear: () => void;
}) {
  const [draft, setDraft] = useState("");

  async function handleSubmit() {
    const nextDraft = draft.trim();
    if (!nextDraft) {
      return;
    }

    setDraft("");
    await onSubmit(nextDraft, currentMode);
  }

  function handleKeyDown(event: KeyboardEvent<HTMLTextAreaElement>) {
    if (event.key !== "Enter" || event.shiftKey) {
      return;
    }

    event.preventDefault();
    void handleSubmit();
  }

  async function handleFileChange(event: ChangeEvent<HTMLInputElement>) {
    const file = event.target.files?.[0];
    event.target.value = "";
    if (!file) {
      return;
    }
    await onUploadDocument(file);
  }

  return (
    <section className={styles.panel}>
      <label className={styles.label} htmlFor="assistant-composer">
        输入你的任务或问题
      </label>
      <textarea
        id="assistant-composer"
        aria-label="输入你的任务或问题"
        className={styles.input}
        rows={COMPOSER_ROWS}
        value={draft}
        placeholder="输入你的任务或问题"
        onChange={(event) => setDraft(event.target.value)}
        onKeyDown={handleKeyDown}
      />

      <div className={styles.footer}>
        <div className={styles.modePills}>
          {MODE_LABELS.map(([mode, label]) => (
            <button
              key={mode}
              type="button"
              className={`${styles.modePill} ${
                currentMode === mode ? styles.modePillActive : ""
              }`}
              onClick={() => onChangeMode(mode)}
            >
              {label}
            </button>
          ))}
        </div>

        <div className={styles.actions}>
          <label className={styles.upload}>
            上传资料
            <input
              type="file"
              accept=".txt,.md,text/plain,text/markdown"
              onChange={(event) => void handleFileChange(event)}
            />
          </label>
          <button type="button" className={styles.secondary} onClick={onClear}>
            清空
          </button>
          <button
            type="button"
            className={styles.primary}
            disabled={isSubmitting}
            onClick={() => void handleSubmit()}
          >
            {isSubmitting ? "处理中..." : "发送"}
          </button>
        </div>
      </div>
    </section>
  );
}
