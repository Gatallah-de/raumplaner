import { describe, expect, it } from "vitest";
import { ApiError, api } from "./api";
import { mockFetch, problem, setCookie } from "@/test/fetch-mock";

function headers(init: RequestInit): Record<string, string> {
  return init.headers as Record<string, string>;
}

describe("api", () => {
  it("returns the JSON body of a successful request", async () => {
    mockFetch().on("GET /api/rooms", { status: 200, body: [{ id: 1 }] });
    await expect(api("/api/rooms")).resolves.toEqual([{ id: 1 }]);
  });

  it("returns undefined for 204 No Content", async () => {
    setCookie("XSRF-TOKEN", "t");
    mockFetch().on("DELETE /api/bookings/1", { status: 204 });
    await expect(api("/api/bookings/1", { method: "DELETE" })).resolves.toBeUndefined();
  });

  it("does not send a CSRF token on GET", async () => {
    setCookie("XSRF-TOKEN", "token-1");
    const fetch = mockFetch().on("GET /api/rooms", { status: 200, body: [] });
    await api("/api/rooms");
    expect(headers(fetch.calls[0].init)["X-XSRF-TOKEN"]).toBeUndefined();
  });

  it("sends the CSRF cookie value as header and the body as JSON", async () => {
    setCookie("XSRF-TOKEN", "token-1");
    const fetch = mockFetch().on("POST /api/bookings", { status: 201, body: { id: 7 } });

    await api("/api/bookings", { method: "POST", body: { roomId: 1 } });

    const init = fetch.calls[0].init;
    expect(headers(init)["X-XSRF-TOKEN"]).toBe("token-1");
    expect(headers(init)["Content-Type"]).toBe("application/json");
    expect(init.body).toBe('{"roomId":1}');
    expect(init.credentials).toBe("same-origin");
  });

  it("fetches a CSRF token first when there is no cookie yet", async () => {
    const fetch = mockFetch()
      .on("GET /api/auth/csrf", { status: 200, body: { headerName: "X-XSRF-TOKEN", token: "fresh" } })
      .on("POST /api/auth/login", { status: 200, body: {} });

    await api("/api/auth/login", { method: "POST", body: {} });

    expect(fetch.calls.map((c) => `${c.method} ${c.path}`)).toEqual(["GET /api/auth/csrf", "POST /api/auth/login"]);
    expect(headers(fetch.calls[1].init)["X-XSRF-TOKEN"]).toBe("fresh");
  });

  it("retries once with a new token when the token was rejected", async () => {
    setCookie("XSRF-TOKEN", "stale");
    const fetch = mockFetch()
      .on("POST /api/auth/logout", problem(403, "CSRF_INVALID", "Missing or invalid CSRF token"))
      .on("POST /api/auth/logout", { status: 204 })
      .on("GET /api/auth/csrf", { status: 200, body: { headerName: "X-XSRF-TOKEN", token: "new" } });

    await api("/api/auth/logout", { method: "POST" });

    expect(fetch.calls.map((c) => c.method + " " + c.path)).toEqual([
      "POST /api/auth/logout",
      "GET /api/auth/csrf",
      "POST /api/auth/logout",
    ]);
    expect(headers(fetch.calls[2].init)["X-XSRF-TOKEN"]).toBe("new");
  });

  it("does not retry other 403 errors", async () => {
    setCookie("XSRF-TOKEN", "t");
    const fetch = mockFetch().on("DELETE /api/bookings/1", problem(403, "NOT_BOOKING_OWNER", "Not yours"));
    await expect(api("/api/bookings/1", { method: "DELETE" })).rejects.toMatchObject({ code: "NOT_BOOKING_OWNER" });
    expect(fetch.calls).toHaveLength(1);
  });

  it("turns Problem Details into an ApiError with code, message and field errors", async () => {
    setCookie("XSRF-TOKEN", "t");
    mockFetch().on(
      "POST /api/auth/register",
      problem(400, "VALIDATION_FAILED", "Request validation failed", [
        { field: "email", message: "must be a well-formed email address" },
        { field: "password", message: "must be at least 10 characters long" },
      ]),
    );

    const error = await api("/api/auth/register", { method: "POST", body: {} }).catch((e: unknown) => e);

    expect(error).toBeInstanceOf(ApiError);
    const apiError = error as ApiError;
    expect(apiError.status).toBe(400);
    expect(apiError.code).toBe("VALIDATION_FAILED");
    expect(apiError.message).toBe("Request validation failed");
    expect(apiError.fieldError("password")).toBe("must be at least 10 characters long");
    expect(apiError.fieldError("displayName")).toBeUndefined();
  });

  it("handles error responses that are not JSON, e.g. from the proxy", async () => {
    mockFetch().on("GET /api/rooms", { status: 502, body: "<html>Bad Gateway</html>", headers: { "Content-Type": "text/html" } });
    await expect(api("/api/rooms")).rejects.toMatchObject({
      status: 502,
      code: "HTTP_502",
      message: "The server had a problem. Please try again later.",
    });
  });

  it("reports an unreachable server as NETWORK_ERROR", async () => {
    mockFetch().on("GET /api/rooms", () => {
      throw new TypeError("Failed to fetch");
    });
    await expect(api("/api/rooms")).rejects.toMatchObject({ status: 0, code: "NETWORK_ERROR" });
  });

  it("passes aborts through unchanged", async () => {
    mockFetch().on("GET /api/rooms", () => {
      throw new DOMException("aborted", "AbortError");
    });
    await expect(api("/api/rooms")).rejects.toMatchObject({ name: "AbortError" });
  });
});
