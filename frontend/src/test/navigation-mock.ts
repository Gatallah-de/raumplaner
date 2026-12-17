import { vi } from "vitest";

/**
 * Shared fake of next/navigation (installed in vitest.setup.ts). Tests set `navigation.pathname`
 * or `navigation.searchParams` and check calls on `navigation.router`.
 */
export const navigation = {
  pathname: "/",
  searchParams: new URLSearchParams(),
  router: { push: vi.fn(), replace: vi.fn(), refresh: vi.fn(), back: vi.fn(), forward: vi.fn(), prefetch: vi.fn() },
};
