import { expect, type Page } from "@playwright/test";

export function demoPassword(): string {
  const password = process.env.DEMO_PASSWORD;
  if (!password) {
    throw new Error("Set DEMO_PASSWORD to the password the stack was seeded with");
  }
  return password;
}

/** A date n days from today on campus, as YYYY-MM-DD. */
export function campusDate(daysAhead: number): string {
  const day = new Date(Date.now() + daysAhead * 24 * 60 * 60 * 1000);
  return new Intl.DateTimeFormat("en-CA", { timeZone: "Europe/Berlin" }).format(day);
}

export async function logIn(page: Page, email: string, path = "/") {
  await page.goto(`/login?next=${encodeURIComponent(path)}`);
  const form = page.getByRole("form", { name: "Log in" });
  await form.getByLabel("Email", { exact: true }).fill(email);
  await form.getByLabel("Password", { exact: true }).fill(demoPassword());
  await form.getByRole("button", { name: "Log in" }).click();
  await expect(page.getByRole("button", { name: "Log out" })).toBeVisible();
}
