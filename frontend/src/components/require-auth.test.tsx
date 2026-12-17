import { screen, waitFor } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { RequireAuth } from "./require-auth";
import { navigation } from "@/test/navigation-mock";
import { ADMIN, STUDENT, renderWithAuth } from "@/test/render";

describe("RequireAuth", () => {
  it("sends visitors to the login page and back afterwards", async () => {
    navigation.pathname = "/admin/rooms";
    renderWithAuth(<RequireAuth>secret</RequireAuth>, { user: null });

    await waitFor(() => expect(navigation.router.replace).toHaveBeenCalledWith("/login?next=%2Fadmin%2Frooms"));
    expect(screen.queryByText("secret")).not.toBeInTheDocument();
  });

  it("shows a loading state until the user is known", () => {
    renderWithAuth(<RequireAuth>secret</RequireAuth>, { user: STUDENT });
    expect(screen.getByRole("status")).toHaveTextContent("Loading");
  });

  it("shows the page to logged-in users", async () => {
    renderWithAuth(<RequireAuth>secret</RequireAuth>, { user: STUDENT });
    expect(await screen.findByText("secret")).toBeInTheDocument();
  });

  it("shows 'no access' for the wrong role", async () => {
    renderWithAuth(<RequireAuth roles={["ADMIN"]}>secret</RequireAuth>, { user: STUDENT });
    expect(await screen.findByRole("alert")).toHaveTextContent("No access");
    expect(screen.queryByText("secret")).not.toBeInTheDocument();
  });

  it("lets admins into admin pages", async () => {
    renderWithAuth(<RequireAuth roles={["ADMIN"]}>secret</RequireAuth>, { user: ADMIN });
    expect(await screen.findByText("secret")).toBeInTheDocument();
  });
});
