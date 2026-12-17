import { vi } from "vitest";

type Reply = { status: number; body?: unknown; headers?: Record<string, string> };
type Handler = (init: RequestInit) => Reply | Promise<Reply>;

/**
 * Replaces global fetch with a small router: `on("POST /api/auth/login", ...)`. Unmatched requests
 * fail the test loudly. Every call is recorded for assertions.
 */
export function mockFetch() {
  const handlers = new Map<string, Handler[]>();
  const calls: { method: string; path: string; init: RequestInit }[] = [];

  const fetchMock = vi.fn(async (input: RequestInfo | URL, init: RequestInit = {}) => {
    const path = String(input);
    const method = init.method ?? "GET";
    calls.push({ method, path, init });
    const queue = handlers.get(`${method} ${path}`);
    if (!queue || queue.length === 0) {
      throw new Error(`Unexpected request: ${method} ${path}`);
    }
    // Several replies for one route are used in order; the last one repeats.
    const handler = queue.length > 1 ? queue.shift()! : queue[0];
    const reply = await handler(init);
    const isJson = reply.body !== undefined && typeof reply.body !== "string";
    return new Response(
      reply.body === undefined ? null : isJson ? JSON.stringify(reply.body) : (reply.body as string),
      {
        status: reply.status,
        headers: {
          ...(isJson ? { "Content-Type": reply.status >= 400 ? "application/problem+json" : "application/json" } : {}),
          ...reply.headers,
        },
      },
    );
  });
  vi.stubGlobal("fetch", fetchMock);

  return {
    calls,
    on(route: string, reply: Reply | Handler) {
      const handler = typeof reply === "function" ? reply : () => reply;
      handlers.set(route, [...(handlers.get(route) ?? []), handler]);
      return this;
    },
  };
}

export function problem(status: number, code: string, detail: string, errors?: { field: string; message: string }[]) {
  return { status, body: { type: "about:blank", title: "Error", status, detail, code, ...(errors ? { errors } : {}) } };
}

/** Sets document.cookie entries for the test (jsdom keeps them until cleared). */
export function setCookie(name: string, value: string) {
  document.cookie = `${name}=${encodeURIComponent(value)}; path=/`;
}

export function clearCookies() {
  for (const cookie of document.cookie.split("; ")) {
    const name = cookie.split("=")[0];
    if (name) {
      document.cookie = `${name}=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/`;
    }
  }
}
