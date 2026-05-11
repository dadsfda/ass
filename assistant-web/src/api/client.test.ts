import { afterEach, describe, expect, it, vi } from "vitest";
import { postSse } from "./client";

function createStream(chunks: string[]) {
  const encoder = new TextEncoder();

  return new ReadableStream<Uint8Array>({
    start(controller) {
      chunks.forEach((chunk) => controller.enqueue(encoder.encode(chunk)));
      controller.close();
    }
  });
}

describe("postSse", () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it("parses spring-style CRLF event boundaries", async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      body: createStream([
        'event:status\r\ndata:{"kind":"status","message":"WebSearch 调用中"}\r\n\r\n',
        'event:done\r\ndata:{"kind":"done","message":"任务执行完成"}\r\n\r\n'
      ])
    });
    vi.stubGlobal("fetch", fetchMock);

    const events: Array<{ event: string; data: { kind: string; message: string } }> = [];

    await postSse<{ kind: string; message: string }>(
      "/api/chat/task-execute/stream",
      { message: "test" },
      (event) => {
        events.push(event);
      }
    );

    expect(events).toEqual([
      {
        event: "status",
        data: {
          kind: "status",
          message: "WebSearch 调用中"
        }
      },
      {
        event: "done",
        data: {
          kind: "done",
          message: "任务执行完成"
        }
      }
    ]);
  });

  it("stops reading immediately after done even if the stream stays open", async () => {
    const encoder = new TextEncoder();
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      body: new ReadableStream<Uint8Array>({
        start(controller) {
          controller.enqueue(
            encoder.encode(
              'event:done\ndata:{"kind":"done","message":"任务执行完成"}\n\n'
            )
          );
        }
      })
    });
    vi.stubGlobal("fetch", fetchMock);

    const events: Array<{ event: string; data: { kind: string; message: string } }> = [];

    await expect(
      Promise.race([
        postSse<{ kind: string; message: string }>(
          "/api/chat/task-execute/stream",
          { message: "test" },
          (event) => {
            events.push(event);
          }
        ),
        new Promise((_, reject) => {
          setTimeout(() => reject(new Error("postSse 未在 done 后结束")), 200);
        })
      ])
    ).resolves.toBeUndefined();

    expect(events).toEqual([
      {
        event: "done",
        data: {
          kind: "done",
          message: "任务执行完成"
        }
      }
    ]);
  });
});
