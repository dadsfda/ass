import { useEffect, useRef, useState, type ReactNode } from "react";
import ReactMarkdown from "react-markdown";
import remarkGfm from "remark-gfm";
import { Prism as SyntaxHighlighter } from "react-syntax-highlighter";
import { oneDark } from "react-syntax-highlighter/dist/esm/styles/prism";
import styles from "./MessageList.module.css";
import type { ChatMessage, RagSource, WorkbenchMode } from "../types";

const MODE_LABELS: Record<WorkbenchMode, string> = {
  dispatch: "智能对话",
  chat: "普通对话",
  rag: "知识问答",
  tool: "工具调用"
};

function formatRelativeTime(iso: string) {
  const now = Date.now();
  const then = new Date(iso).getTime();
  const diffSeconds = Math.floor((now - then) / 1000);

  if (diffSeconds < 60) {
    return "刚刚";
  }

  const diffMinutes = Math.floor(diffSeconds / 60);
  if (diffMinutes < 60) {
    return `${diffMinutes} 分钟前`;
  }

  const diffHours = Math.floor(diffMinutes / 60);
  if (diffHours < 24) {
    return `${diffHours} 小时前`;
  }

  return new Intl.DateTimeFormat("zh-CN", {
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
    hour12: false
  }).format(new Date(iso));
}

function CodeBlock({ language, children }: { language: string; children: string }) {
  const [copied, setCopied] = useState(false);

  function handleCopy() {
    navigator.clipboard.writeText(children).then(() => {
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    });
  }

  return (
    <div className={styles.codeBlock}>
      <div className={styles.codeBlockHeader}>
        <span className={styles.codeBlockLang}>{language || "code"}</span>
        <button
          type="button"
          className={`${styles.codeCopyBtn} ${copied ? styles.codeCopyBtnCopied : ""}`}
          onClick={handleCopy}
        >
          {copied ? "已复制" : "复制"}
        </button>
      </div>
      <SyntaxHighlighter
        style={oneDark}
        language={language || "text"}
        PreTag="div"
        customStyle={{ margin: 0, background: "#0f172a" }}
      >
        {children}
      </SyntaxHighlighter>
    </div>
  );
}

function formatInlineSources(content: string, sources?: RagSource[]) {
  if (!sources?.length) {
    return content;
  }

  return content.replace(/\[来源(\d+)\]/g, (match, rawIndex) => {
    const sourceIndex = Number(rawIndex) - 1;
    const source = sources[sourceIndex];
    if (!source) {
      return match;
    }
    return `[${source.fileName} · 片段 ${source.chunkIndex}]`;
  });
}

function MarkdownRenderer({ content }: { content: string }) {
  return (
    <div className={styles.markdown}>
      <ReactMarkdown
        remarkPlugins={[remarkGfm]}
        components={{
          code({ className, children, ...props }) {
            const match = /language-(\w+)/.exec(className || "");
            const codeString = String(children).replace(/\n$/, "");

            if (match || codeString.includes("\n")) {
              return (
                <CodeBlock language={match?.[1] ?? ""}>
                  {codeString}
                </CodeBlock>
              );
            }

            return (
              <code className={className} {...props}>
                {children}
              </code>
            );
          }
        }}
      >
        {content}
      </ReactMarkdown>
    </div>
  );
}

function MessageContent({ message }: { message: ChatMessage }) {
  if (message.messageType === "status") {
    return (
      <div className={styles.statusMessage}>
        <span className={styles.statusPulse} aria-hidden="true" />
        <p className={styles.plainText}>{message.content}</p>
      </div>
    );
  }

  if (message.role === "user") {
    return <p className={styles.plainText}>{message.content}</p>;
  }

  return <MarkdownRenderer content={formatInlineSources(message.content, message.sources)} />;
}

function MessageSources({ message }: { message: ChatMessage }) {
  const [expanded, setExpanded] = useState(false);

  if (message.role !== "assistant" || !message.sources?.length) {
    return null;
  }

  const sources = message.sources;
  const visibleSources = expanded ? sources : sources.slice(0, 2);
  const hasMore = sources.length > 2;

  return (
    <section className={styles.sources} aria-label="引用来源">
      <button
        type="button"
        className={styles.sourcesToggle}
        onClick={() => setExpanded((prev) => !prev)}
      >
        <span
          className={`${styles.sourcesToggleArrow} ${expanded ? styles.sourcesToggleArrowOpen : ""}`}
          aria-hidden="true"
        >
          &#9654;
        </span>
        引用来源 ({sources.length})
      </button>

      <ul className={styles.sourceList}>
        {visibleSources.map((source) => (
          <li
            className={styles.sourceItem}
            key={`${source.documentId}-${source.chunkIndex}`}
          >
            <div className={styles.sourceMeta}>
              <strong>{source.fileName}</strong>
              <span>片段 {source.chunkIndex}</span>
            </div>
            <p>{source.snippet}</p>
          </li>
        ))}
      </ul>

      {hasMore && !expanded ? (
        <button
          type="button"
          className={styles.sourcesToggle}
          onClick={() => setExpanded(true)}
          style={{ marginTop: 6 }}
        >
          查看其余 {sources.length - 2} 条来源
        </button>
      ) : null}
    </section>
  );
}

export function MessageList({ messages }: { messages: ChatMessage[] }) {
  const latestMessageRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    latestMessageRef.current?.scrollIntoView({
      behavior: "smooth",
      block: "end"
    });
  }, [messages]);

  return (
    <section className={styles.panel}>
      {messages.length === 0 ? (
        <article className={styles.emptyCard}>
          <div className={styles.emptyBadge}>A</div>
          <div>
            <strong>主秘书已准备就绪</strong>
            <p>你可以直接提出任务，系统会理解需求、分发场景秘书并生成交付结果。</p>
          </div>
        </article>
      ) : (
        <div className={styles.list}>
          {messages.map((message) => {
            const isUser = message.role === "user";
            const roleLabel =
              message.role === "assistant"
                ? "AI 秘书"
                : message.role === "system"
                  ? "系统"
                  : "张明";
            const modeLabel =
              message.messageType === "plan"
                ? "任务规划"
                : message.messageType === "status"
                  ? "执行状态"
                  : MODE_LABELS[message.mode];

            return (
              <article
                key={message.id}
                className={`${styles.row} ${isUser ? styles.rowUser : ""} ${
                  message.messageType === "status" ? styles.rowStatus : ""
                } ${message.messageType === "plan" ? styles.rowPlan : ""}`}
              >
                <div className={`${styles.avatar} ${isUser ? styles.avatarUser : ""}`}>
                  {isUser ? "张" : "A"}
                </div>
                <div className={styles.card}>
                  <header className={styles.meta}>
                    <strong>{roleLabel}</strong>
                    <span>{modeLabel}</span>
                    <time className={styles.metaTime}>{formatRelativeTime(message.createdAt)}</time>
                  </header>
                  <MessageContent message={message} />
                  <MessageSources message={message} />
                </div>
              </article>
            );
          })}
          <div ref={latestMessageRef} aria-hidden="true" />
        </div>
      )}
    </section>
  );
}
