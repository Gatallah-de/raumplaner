import { render } from "@testing-library/react";
import type { ReactElement } from "react";
import { AuthProvider } from "@/components/auth-provider";
import type { User } from "@/lib/auth";
import { mockFetch, problem } from "./fetch-mock";

export const STUDENT: User = { id: 1, email: "student@example.com", displayName: "Sam Student", role: "STUDENT" };
export const STAFF: User = { id: 2, email: "staff@example.com", displayName: "Sophie Staff", role: "STAFF" };
export const ADMIN: User = { id: 3, email: "admin@example.com", displayName: "Alex Admin", role: "ADMIN" };

type FetchMock = ReturnType<typeof mockFetch>;

/**
 * Renders inside a real AuthProvider. `user: null` means "not logged in" (/api/auth/me answers
 * 401). `routes` registers replies before rendering, for components that load data on mount.
 * Returns the fetch mock so tests can add more routes and inspect calls.
 */
export function renderWithAuth(
  ui: ReactElement,
  { user, routes }: { user: User | null; routes?: (fetch: FetchMock) => void },
) {
  const fetch = mockFetch().on(
    "GET /api/auth/me",
    user ? { status: 200, body: user } : problem(401, "UNAUTHENTICATED", "Authentication required"),
  );
  routes?.(fetch);
  return { fetch, ...render(<AuthProvider>{ui}</AuthProvider>) };
}
