import { expect, test } from "@playwright/test";
import { campusDate, logIn } from "./helpers";

test("a student finds a free seminar room, books it and cancels the booking", async ({ page }) => {
  const date = campusDate(7);
  const title = `E2E study session ${Date.now()}`;
  await logIn(page, "student@example.com");

  // Search: next week, 10:00-11:00, seminar rooms.
  const search = page.getByRole("search", { name: "Find a room" });
  await search.getByLabel("Date", { exact: true }).fill(date);
  await search.getByLabel("From", { exact: true }).selectOption("10:00");
  await search.getByLabel("To", { exact: true }).selectOption("11:00");
  await search.getByLabel("Room type", { exact: true }).selectOption("SEMINAR");
  await search.getByRole("button", { name: "Search" }).click();

  const results = page.getByRole("region", { name: "Rooms" });
  await expect(results).toContainText("free on");
  const bookLink = results.getByRole("link", { name: /^Book this room / }).first();
  const roomName = (await bookLink.getAttribute("aria-label"))!.replace("Book this room ", "");
  await bookLink.click();

  // The booking form is filled in from the search; only the title is missing.
  const form = page.getByRole("form", { name: `Book ${roomName}` });
  await expect(form.getByLabel("Date", { exact: true })).toHaveValue(date);
  await form.getByLabel("Title", { exact: true }).fill(title);
  await form.getByRole("button", { name: "Book" }).click();
  await expect(page.getByRole("status").filter({ hasText: `Booked ${roomName}` })).toContainText("10:00–11:00");

  // My bookings: it is there; cancel it.
  await page.getByRole("navigation", { name: "Main" }).getByRole("link", { name: "My bookings" }).click();
  const upcoming = page.getByRole("list", { name: "Upcoming bookings" });
  const item = upcoming.getByRole("listitem").filter({ hasText: title });
  await expect(item).toBeVisible();
  await item.getByRole("button", { name: "Cancel booking" }).click();
  await item.getByRole("button", { name: "Yes, cancel" }).click();
  await expect(upcoming.getByText(title)).toHaveCount(0);

  await page.getByRole("button", { name: "Log out" }).click();
  await expect(page.getByRole("link", { name: "Log in" })).toBeVisible();
});

test("a student cannot open room management; an admin can", async ({ page, browser }) => {
  await logIn(page, "student@example.com");
  await expect(page.getByRole("link", { name: "Manage rooms" })).toHaveCount(0);
  await page.goto("/admin/rooms");
  await expect(page.getByText("No access")).toBeVisible();

  const adminPage = await (await browser.newContext()).newPage();
  await logIn(adminPage, "admin@example.com", "/admin/rooms");
  const table = adminPage.getByRole("table", { name: "All rooms" });
  for (const name of ["S-101", "L-001", "Lab-1"]) {
    await expect(table.getByRole("rowheader", { name })).toBeVisible();
  }
});

test("a wrong password shows an error", async ({ page }) => {
  // One attempt only: every e2e request comes from the same IP, and failures there add up across
  // runs towards the IP lock. The lock itself is tested in the backend and in login-form.test.tsx.
  await page.goto("/login");
  const form = page.getByRole("form", { name: "Log in" });
  await form.getByLabel("Email", { exact: true }).fill(`nobody-${Date.now()}@example.com`);
  await form.getByLabel("Password", { exact: true }).fill("wrong password");
  await form.getByRole("button", { name: "Log in" }).click();
  await expect(form.getByRole("alert")).toContainText("Invalid email or password");
});
