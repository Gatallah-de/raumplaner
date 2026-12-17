import { render, screen } from "@testing-library/react";
import type { ReactElement } from "react";
import { AuthProvider } from "@/components/auth-provider";
import { ConfigProvider } from "@/components/config-provider";
import type { CampusConfig } from "@/lib/config";
import type { User } from "@/lib/auth";
import { mockFetch, problem } from "./fetch-mock";

export const STUDENT: User = { id: 1, email: "student@example.com", displayName: "Sam Student", role: "STUDENT" };
export const STAFF: User = { id: 2, email: "staff@example.com", displayName: "Sophie Staff", role: "STAFF" };
export const ADMIN: User = { id: 3, email: "admin@example.com", displayName: "Alex Admin", role: "ADMIN" };

type FetchMock = ReturnType<typeof mockFetch>;

export const CONFIG: CampusConfig = {
  timeZone: "Europe/Berlin",
  opensAt: "07:00:00",
  closesAt: "22:00:00",
  slotMinutes: 15,
  maxDurationMinutes: 240,
  weeklyLimits: { student: 5, staff: 20 },
};

/** Rendered once the ConfigProvider shows its children, so tests start with the config loaded. */
function ConfigReady() {
  return <span data-testid="config-ready" hidden />;
}

/** Renders inside the ConfigProvider (GET /api/config answered with CONFIG), without auth. */
export async function renderWithConfig(ui: ReactElement, routes?: (fetch: FetchMock) => void) {
  const fetch = mockFetch().on("GET /api/config", { status: 200, body: CONFIG });
  routes?.(fetch);
  const result = render(
    <ConfigProvider>
      <ConfigReady />
      {ui}
    </ConfigProvider>,
  );
  await screen.findByTestId("config-ready");
  return { fetch, ...result };
}

/**
 * Renders inside a real AuthProvider. `user: null` means "not logged in" (/api/auth/me answers
 * 401); "pending" means /api/auth/me never answers, to test loading states. `routes` registers replies before rendering, for components that load data on mount.
 * Returns the fetch mock so tests can add more routes and inspect calls.
 */
export async function renderWithAuth(
  ui: ReactElement,
  { user, routes }: { user: User | null | "pending"; routes?: (fetch: FetchMock) => void },
) {
  const fetch = mockFetch()
    .on("GET /api/config", { status: 200, body: CONFIG })
    .on(
      "GET /api/auth/me",
      user === "pending"
        ? () => new Promise<never>(() => undefined)
        : user
          ? { status: 200, body: user }
          : problem(401, "UNAUTHENTICATED", "Authentication required"),
    );
  routes?.(fetch);
  const result = render(
    <ConfigProvider>
      <ConfigReady />
      <AuthProvider>{ui}</AuthProvider>
    </ConfigProvider>,
  );
  await screen.findByTestId("config-ready");
  return { fetch, ...result };
}
