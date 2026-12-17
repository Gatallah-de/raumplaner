import "@testing-library/jest-dom/vitest";
import { cleanup } from "@testing-library/react";
import { afterEach, vi } from "vitest";
import { clearCookies } from "./src/test/fetch-mock";
import { navigation } from "./src/test/navigation-mock";

vi.mock("next/navigation", async () => {
  const { navigation } = await import("./src/test/navigation-mock");
  return {
    usePathname: () => navigation.pathname,
    useRouter: () => navigation.router,
    useSearchParams: () => navigation.searchParams,
  };
});

afterEach(() => {
  cleanup();
  clearCookies();
  vi.unstubAllGlobals();
  vi.clearAllMocks();
  navigation.pathname = "/";
  navigation.searchParams = new URLSearchParams();
});
