import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import { RegisterForm } from "./register-form";
import { problem, setCookie } from "@/test/fetch-mock";
import { navigation } from "@/test/navigation-mock";
import { STUDENT, renderWithAuth } from "@/test/render";

async function fill(fields: { name: string; email: string; password: string; confirm: string }) {
  const user = userEvent.setup();
  await user.type(screen.getByLabelText("Name"), fields.name);
  await user.type(screen.getByLabelText("Email"), fields.email);
  await user.type(screen.getByLabelText("Password"), fields.password);
  await user.type(screen.getByLabelText("Repeat password"), fields.confirm);
  await user.click(screen.getByRole("button", { name: "Create account" }));
}

const VALID = { name: "Sam Student", email: "sam@example.com", password: "long enough password", confirm: "long enough password" };

describe("RegisterForm", () => {
  it("registers, logs in and goes to the start page", async () => {
    setCookie("XSRF-TOKEN", "t");
    const { fetch } = await renderWithAuth(<RegisterForm />, { user: null });
    fetch
      .on("POST /api/auth/register", { status: 201, body: STUDENT })
      .on("POST /api/auth/login", { status: 200, body: STUDENT });

    await fill(VALID);

    await waitFor(() => expect(navigation.router.replace).toHaveBeenCalledWith("/"));
    const register = fetch.calls.find((c) => c.path === "/api/auth/register")!;
    expect(JSON.parse(register.init.body as string)).toEqual({
      email: "sam@example.com",
      password: "long enough password",
      displayName: "Sam Student",
    });
    expect(fetch.calls.map((c) => c.path)).toContain("/api/auth/login");
  });

  it("checks that both passwords match before sending anything", async () => {
    const { fetch } = await renderWithAuth(<RegisterForm />, { user: null });

    await fill({ ...VALID, confirm: "something else entirely" });

    expect(screen.getByLabelText("Repeat password")).toHaveAccessibleDescription("The passwords do not match");
    expect(fetch.calls.map((c) => c.path)).toEqual(["/api/config", "/api/auth/me"]);
  });

  it("shows each field error from the backend at its field", async () => {
    setCookie("XSRF-TOKEN", "t");
    const { fetch } = await renderWithAuth(<RegisterForm />, { user: null });
    fetch.on(
      "POST /api/auth/register",
      problem(400, "VALIDATION_FAILED", "Request validation failed", [
        { field: "displayName", message: "size must be between 0 and 100" },
        { field: "email", message: "must be a well-formed email address" },
      ]),
    );

    await fill(VALID);

    await waitFor(() => expect(screen.getByLabelText("Name")).toHaveAccessibleDescription("size must be between 0 and 100"));
    expect(screen.getByLabelText("Email")).toHaveAccessibleDescription("must be a well-formed email address");
    expect(screen.getByLabelText("Password")).not.toHaveAttribute("aria-invalid");
  });

  it("shows a taken email address as a form error", async () => {
    setCookie("XSRF-TOKEN", "t");
    const { fetch } = await renderWithAuth(<RegisterForm />, { user: null });
    fetch.on("POST /api/auth/register", problem(409, "EMAIL_TAKEN", "An account with this e-mail address already exists"));

    await fill(VALID);

    expect(await screen.findByRole("alert")).toHaveTextContent("An account with this e-mail address already exists");
    expect(navigation.router.replace).not.toHaveBeenCalled();
  });
});
