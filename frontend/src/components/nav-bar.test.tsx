import { screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import { NavBar } from "./nav-bar";
import { setCookie } from "@/test/fetch-mock";
import { navigation } from "@/test/navigation-mock";
import { ADMIN, STAFF, STUDENT, renderWithAuth } from "@/test/render";

async function linkNames() {
  const nav = await screen.findByRole("navigation", { name: "Main" });
  await waitFor(() => expect(within(nav).getAllByRole("link").length).toBeGreaterThan(1));
  return within(nav).getAllByRole("link").map((link) => link.textContent);
}

describe("NavBar", () => {
  it("offers login and registration to visitors", async () => {
    await renderWithAuth(<NavBar />, { user: null });
    expect(await linkNames()).toEqual(["Raumplaner", "Log in", "Register"]);
  });

  it.each([
    ["student", STUDENT],
    ["staff", STAFF],
  ])("shows %s members the booking links but not room management", async (_, user) => {
    await renderWithAuth(<NavBar />, { user });
    expect(await linkNames()).toEqual(["Raumplaner", "Find a room", "My bookings"]);
    expect(screen.getByText(user.displayName)).toBeInTheDocument();
  });

  it("shows admins room management", async () => {
    await renderWithAuth(<NavBar />, { user: ADMIN });
    expect(await linkNames()).toEqual(["Raumplaner", "Find a room", "My bookings", "Manage rooms"]);
    expect(screen.getByText("Admin")).toBeInTheDocument();
  });

  it("marks the current page", async () => {
    navigation.pathname = "/bookings";
    await renderWithAuth(<NavBar />, { user: STUDENT });
    expect(await screen.findByRole("link", { name: "My bookings" })).toHaveAttribute("aria-current", "page");
    expect(screen.getByRole("link", { name: "Find a room" })).not.toHaveAttribute("aria-current");
  });

  it("logs out and goes to the login page", async () => {
    setCookie("XSRF-TOKEN", "t");
    const { fetch } = await renderWithAuth(<NavBar />, { user: STUDENT });
    fetch.on("POST /api/auth/logout", { status: 204 });

    await userEvent.click(await screen.findByRole("button", { name: "Log out" }));

    await waitFor(() => expect(navigation.router.push).toHaveBeenCalledWith("/login"));
    expect(fetch.calls.map((c) => `${c.method} ${c.path}`)).toContain("POST /api/auth/logout");
    expect(await screen.findByRole("link", { name: "Log in" })).toBeInTheDocument();
  });
});
