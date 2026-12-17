import { screen, waitFor } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { RequireAuth } from "./require-auth";
import { navigation } from "@/test/navigation-mock";
import { ADMIN, STUDENT, renderWithAuth } from "@/test/render";

describe("RequireAuth", () => {
  it("sends visitors to the login page and back afterwards, query included", async () => {
    window.history.pushState({}, "", "/rooms/1?week=2027-03-01");
    await renderWithAuth(<RequireAuth>secret</RequireAuth>, { user: null });

    await waitFor(() =>
      expect(navigation.router.replace).toHaveBeenCalledWith("/login?next=%2Frooms%2F1%3Fweek%3D2027-03-01"),
    );
    window.history.pushState({}, "", "/");
    expect(screen.queryByText("secret")).not.toBeInTheDocument();
  });

  it("shows a loading state until the user is known", async () => {
    await renderWithAuth(<RequireAuth>secret</RequireAuth>, { user: "pending" });
    expect(screen.getByRole("status")).toHaveTextContent("Loading");
    expect(screen.queryByText("secret")).not.toBeInTheDocument();
  });

  it("shows the page to logged-in users", async () => {
    await renderWithAuth(<RequireAuth>secret</RequireAuth>, { user: STUDENT });
    expect(await screen.findByText("secret")).toBeInTheDocument();
  });

  it("shows 'no access' for the wrong role", async () => {
    await renderWithAuth(<RequireAuth roles={["ADMIN"]}>secret</RequireAuth>, { user: STUDENT });
    expect(await screen.findByRole("alert")).toHaveTextContent("No access");
    expect(screen.queryByText("secret")).not.toBeInTheDocument();
  });

  it("lets admins into admin pages", async () => {
    await renderWithAuth(<RequireAuth roles={["ADMIN"]}>secret</RequireAuth>, { user: ADMIN });
    expect(await screen.findByText("secret")).toBeInTheDocument();
  });
});
