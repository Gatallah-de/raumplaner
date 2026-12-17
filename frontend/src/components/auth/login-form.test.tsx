import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import { LoginForm } from "./login-form";
import { problem, setCookie } from "@/test/fetch-mock";
import { navigation } from "@/test/navigation-mock";
import { STUDENT, renderWithAuth } from "@/test/render";

async function fillAndSubmit(email: string, password: string) {
  const user = userEvent.setup();
  await user.type(screen.getByLabelText("Email"), email);
  await user.type(screen.getByLabelText("Password"), password);
  await user.click(screen.getByRole("button", { name: "Log in" }));
}

describe("LoginForm", () => {
  it("logs in and goes to the page from ?next=", async () => {
    setCookie("XSRF-TOKEN", "t");
    const { fetch } = await renderWithAuth(<LoginForm next="/bookings" />, { user: null });
    fetch.on("POST /api/auth/login", { status: 200, body: STUDENT });

    await fillAndSubmit("student@example.com", "correct password");

    await waitFor(() => expect(navigation.router.replace).toHaveBeenCalledWith("/bookings"));
    const login = fetch.calls.find((c) => c.path === "/api/auth/login")!;
    expect(JSON.parse(login.init.body as string)).toEqual({ email: "student@example.com", password: "correct password" });
  });

  it("never redirects to another site", async () => {
    setCookie("XSRF-TOKEN", "t");
    const { fetch } = await renderWithAuth(<LoginForm next="https://evil.example" />, { user: null });
    fetch.on("POST /api/auth/login", { status: 200, body: STUDENT });

    await fillAndSubmit("student@example.com", "correct password");

    await waitFor(() => expect(navigation.router.replace).toHaveBeenCalledWith("/"));
  });

  it("shows the backend's message for wrong credentials and lets the user try again", async () => {
    setCookie("XSRF-TOKEN", "t");
    const { fetch } = await renderWithAuth(<LoginForm next={null} />, { user: null });
    fetch.on("POST /api/auth/login", problem(401, "INVALID_CREDENTIALS", "Invalid email or password"));

    await fillAndSubmit("student@example.com", "wrong password");

    expect(await screen.findByRole("alert")).toHaveTextContent("Invalid email or password");
    expect(screen.getByRole("button", { name: "Log in" })).toBeEnabled();
    expect(navigation.router.replace).not.toHaveBeenCalled();
  });

  it("shows the lock message after too many failed attempts", async () => {
    setCookie("XSRF-TOKEN", "t");
    const { fetch } = await renderWithAuth(<LoginForm next={null} />, { user: null });
    fetch.on(
      "POST /api/auth/login",
      problem(429, "LOGIN_LOCKED", "Too many failed login attempts. Try again in 15 minutes."),
    );

    await fillAndSubmit("student@example.com", "right password");

    expect(await screen.findByRole("alert")).toHaveTextContent("Too many failed login attempts. Try again in 15 minutes.");
    expect(navigation.router.replace).not.toHaveBeenCalled();
  });

  it("shows field errors at their fields", async () => {
    setCookie("XSRF-TOKEN", "t");
    const { fetch } = await renderWithAuth(<LoginForm next={null} />, { user: null });
    fetch.on(
      "POST /api/auth/login",
      problem(400, "VALIDATION_FAILED", "Request validation failed", [
        { field: "password", message: "must be at most 72 bytes long" },
      ]),
    );

    await fillAndSubmit("student@example.com", "x");

    const password = screen.getByLabelText("Password");
    await waitFor(() => expect(password).toHaveAttribute("aria-invalid", "true"));
    expect(password).toHaveAccessibleDescription("must be at most 72 bytes long");
    expect(screen.getByRole("alert")).toHaveTextContent("Please correct the highlighted fields.");
  });

  it("explains when the server cannot be reached", async () => {
    setCookie("XSRF-TOKEN", "t");
    const { fetch } = await renderWithAuth(<LoginForm next={null} />, { user: null });
    fetch.on("POST /api/auth/login", () => {
      throw new TypeError("Failed to fetch");
    });

    await fillAndSubmit("student@example.com", "correct password");

    expect(await screen.findByRole("alert")).toHaveTextContent("The server could not be reached");
  });

  it("sends users who are already logged in straight on", async () => {
    await renderWithAuth(<LoginForm next="/bookings" />, { user: STUDENT });
    await waitFor(() => expect(navigation.router.replace).toHaveBeenCalledWith("/bookings"));
  });
});
