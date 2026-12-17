import { expect, test } from "@playwright/test";
import { campusDate, logIn } from "./helpers";

// Not part of the smoke tests: SCREENSHOTS=1 npm run e2e -- screenshots
// Refreshes the README images in docs/screenshots from a freshly seeded stack.
test.skip(!process.env.SCREENSHOTS, "set SCREENSHOTS=1 to refresh the README screenshots");
test.use({ viewport: { width: 1280, height: 800 }, colorScheme: "light" });

const shot = (name: string) => ({ path: `../docs/screenshots/${name}.png`, fullPage: true });

test("README screenshots", async ({ page, browser }) => {
  const date = campusDate(2);
  await logIn(page, "student@example.com");

  await page.goto(`/?date=${date}&from=14:00&to=15:00&people=4`);
  await expect(page.getByRole("region", { name: "Rooms" })).toContainText("free on");
  await page.screenshot(shot("search"));

  const response = await page.request.get("/api/rooms");
  expect(response.ok()).toBeTruthy();
  const rooms = (await response.json()) as { id: number; name: string }[];
  const id = rooms.find((r) => r.name === "S-101")!.id;
  await page.goto(`/rooms/${id}?date=${date}&from=16:00&to=17:00`);
  await expect(page.getByRole("form", { name: "Book S-101" })).toBeVisible();
  await page.screenshot(shot("week-view"));

  await page.goto("/bookings");
  await expect(page.getByRole("list", { name: "Upcoming bookings" })).toBeVisible();
  await page.screenshot(shot("my-bookings"));

  const admin = await (await browser.newContext({ viewport: { width: 1280, height: 800 }, colorScheme: "light" })).newPage();
  await logIn(admin, "admin@example.com", "/admin/rooms");
  await expect(admin.getByRole("table", { name: "All rooms" })).toBeVisible();
  await admin.screenshot(shot("admin-rooms"));
});
