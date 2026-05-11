export class ApiError extends Error {
  constructor(message: string, public readonly status?: number) {
    super(message);
    this.name = "ApiError";
  }
}

interface ParsedSseEvent<TData> {
  event: string;
  data: TData;
}

export async function postJson<TResponse>(
  path: string,
  body: unknown
): Promise<TResponse> {
  const response = await fetch(path, {
    method: "POST",
    headers: {
      "Content-Type": "application/json"
    },
    body: JSON.stringify(body)
  });

  const raw = await response.text();
  const data = raw ? JSON.parse(raw) : {};

  if (!response.ok) {
    throw new ApiError(data.message ?? "请求失败", response.status);
  }

  return data as TResponse;
}

export async function postSse<TData>(
  path: string,
  body: unknown,
  onEvent: (event: ParsedSseEvent<TData>) => void
) {
  const response = await fetch(path, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      Accept: "text/event-stream"
    },
    body: JSON.stringify(body)
  });

  if (!response.ok) {
    const raw = await response.text();
    const data = raw ? JSON.parse(raw) : {};
    throw new ApiError(data.message ?? "请求失败", response.status);
  }

  if (!response.body) {
    throw new ApiError("流式响应体不可用");
  }

  const reader = response.body.getReader();
  const decoder = new TextDecoder("utf-8");
  let buffer = "";
  let sawTerminalEvent = false;

  while (true) {
    const { done, value } = await reader.read();
    buffer += decoder.decode(value ?? new Uint8Array(), { stream: !done });

    let boundary = findSseBoundary(buffer);
    while (boundary) {
      const rawEvent = buffer.slice(0, boundary.index);
      buffer = buffer.slice(boundary.index + boundary.length);

      const parsedEvent = parseSseEvent<TData>(rawEvent);
      if (parsedEvent) {
        onEvent(parsedEvent);
        if (parsedEvent.event === "done" || parsedEvent.event === "error") {
          sawTerminalEvent = true;
          break;
        }
      }

      boundary = findSseBoundary(buffer);
    }

    if (sawTerminalEvent) {
      return;
    }

    if (done) {
      const parsedEvent = parseSseEvent<TData>(buffer);
      if (parsedEvent) {
        onEvent(parsedEvent);
      }
      break;
    }
  }
}

function parseSseEvent<TData>(rawEvent: string): ParsedSseEvent<TData> | null {
  const normalizedEvent = rawEvent.replace(/\r/g, "").trim();
  if (!normalizedEvent) {
    return null;
  }

  let eventName = "message";
  const dataLines: string[] = [];

  for (const line of normalizedEvent.split("\n")) {
    if (line.startsWith("event:")) {
      eventName = line.slice("event:".length).trim();
      continue;
    }

    if (line.startsWith("data:")) {
      dataLines.push(line.slice("data:".length).trim());
    }
  }

  if (!dataLines.length) {
    return null;
  }

  return {
    event: eventName,
    data: JSON.parse(dataLines.join("\n")) as TData
  };
}

function findSseBoundary(buffer: string) {
  const crlfBoundaryIndex = buffer.indexOf("\r\n\r\n");
  const lfBoundaryIndex = buffer.indexOf("\n\n");

  if (crlfBoundaryIndex === -1 && lfBoundaryIndex === -1) {
    return null;
  }

  if (crlfBoundaryIndex !== -1 && (lfBoundaryIndex === -1 || crlfBoundaryIndex < lfBoundaryIndex)) {
    return { index: crlfBoundaryIndex, length: 4 };
  }

  return { index: lfBoundaryIndex, length: 2 };
}
