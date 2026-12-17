import { describe, expect, it } from "vitest";
import { safeNextPath } from "./auth";

describe("safeNextPath", () => {
  it.each([
    ["/bookings", "/bookings"],
    ["/admin/rooms?x=1", "/admin/rooms?x=1"],
    [null, "/"],
    ["", "/"],
    ["https://evil.example", "/"],
    ["//evil.example", "/"],
    ["/\\evil.example", "/"], // browsers read "/\" like "//"
    ["javascript:alert(1)", "/"],
  ])("%s -> %s", (input, expected) => {
    expect(safeNextPath(input)).toBe(expected);
  });
});
