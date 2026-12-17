/**
 * The one way the frontend talks to the backend. It
 * - sends the CSRF token (cookie XSRF-TOKEN -> header X-XSRF-TOKEN) on every changing request,
 *   fetching a token first if there is none yet, and retrying once if the token was rejected;
 * - turns every failure into an {@link ApiError}: backend errors (RFC 9457 Problem Details with
 *   `code` and `errors`), unexpected responses and network failures alike.
 */

export type FieldError = { field: string; message: string };

export class ApiError extends Error {
  constructor(
    /** HTTP status; 0 if the server could not be reached. */
    readonly status: number,
    /** Machine-readable code from the backend, e.g. BOOKING_CONFLICT. */
    readonly code: string,
    message: string,
    readonly fieldErrors: FieldError[] = [],
  ) {
    super(message);
    this.name = "ApiError";
  }

  /** The first message for a field, if the backend reported one. */
  fieldError(field: string): string | undefined {
    return this.fieldErrors.find((e) => e.field === field)?.message;
  }
}

const CSRF_COOKIE = "XSRF-TOKEN";
const CSRF_HEADER = "X-XSRF-TOKEN";
const SAFE_METHODS = new Set(["GET", "HEAD", "OPTIONS"]);

type Method = "GET" | "POST" | "PUT" | "DELETE";

export type RequestOptions = {
  method?: Method;
  /** Sent as JSON. */
  body?: unknown;
  signal?: AbortSignal;
};

function readCookie(name: string): string | undefined {
  const prefix = `${name}=`;
  const entry = document.cookie.split("; ").find((c) => c.startsWith(prefix));
  return entry ? decodeURIComponent(entry.slice(prefix.length)) : undefined;
}

/** The current token: from the cookie, or freshly issued by the backend. */
async function csrfToken(forceNew: boolean): Promise<string> {
  const existing = forceNew ? undefined : readCookie(CSRF_COOKIE);
  if (existing) {
    return existing;
  }
  const response = await send("/api/auth/csrf", { method: "GET" }, undefined);
  const body = (await response.json()) as { token: string };
  return body.token;
}

async function send(path: string, options: RequestOptions, token: string | undefined): Promise<Response> {
  const headers: Record<string, string> = { Accept: "application/json" };
  if (options.body !== undefined) {
    headers["Content-Type"] = "application/json";
  }
  if (token) {
    headers[CSRF_HEADER] = token;
  }
  try {
    const response = await fetch(path, {
      method: options.method ?? "GET",
      headers,
      body: options.body === undefined ? undefined : JSON.stringify(options.body),
      credentials: "same-origin",
      signal: options.signal,
    });
    if (!response.ok) {
      throw await toApiError(response);
    }
    return response;
  } catch (error) {
    if (error instanceof ApiError || (error instanceof DOMException && error.name === "AbortError")) {
      throw error;
    }
    throw new ApiError(0, "NETWORK_ERROR", "The server could not be reached. Please try again.");
  }
}

async function toApiError(response: Response): Promise<ApiError> {
  const type = response.headers.get("Content-Type") ?? "";
  if (type.includes("json")) {
    try {
      const problem = (await response.json()) as {
        code?: string;
        detail?: string;
        title?: string;
        errors?: FieldError[];
      };
      return new ApiError(
        response.status,
        problem.code ?? `HTTP_${response.status}`,
        problem.detail ?? problem.title ?? response.statusText,
        Array.isArray(problem.errors) ? problem.errors : [],
      );
    } catch {
      // Not valid JSON after all; fall through.
    }
  }
  // E.g. the proxy's own error page when the backend is down.
  const message =
    response.status >= 500
      ? "The server had a problem. Please try again later."
      : `Unexpected response (${response.status}).`;
  return new ApiError(response.status, `HTTP_${response.status}`, message);
}

/** Calls the backend and returns the parsed JSON body (undefined for 204 No Content). */
export async function api<T = void>(path: string, options: RequestOptions = {}): Promise<T> {
  const method = options.method ?? "GET";
  const needsCsrf = !SAFE_METHODS.has(method);

  let response: Response;
  try {
    response = await send(path, options, needsCsrf ? await csrfToken(false) : undefined);
  } catch (error) {
    // The token can be stale, e.g. after the session expired. Get a new one and try once more.
    if (needsCsrf && error instanceof ApiError && error.code === "CSRF_INVALID") {
      response = await send(path, options, await csrfToken(true));
    } else {
      throw error;
    }
  }
  if (response.status === 204 || response.headers.get("Content-Length") === "0") {
    return undefined as T;
  }
  return (await response.json()) as T;
}
