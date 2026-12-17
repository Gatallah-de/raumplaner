import { screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import { MyBookings } from "./my-bookings";
import { problem, setCookie } from "@/test/fetch-mock";
import { booking } from "@/test/fixtures";
import { navigation } from "@/test/navigation-mock";
import { STUDENT, renderWithAuth } from "@/test/render";

const NOW = new Date("2027-03-01T07:00:00Z");

describe("MyBookings", () => {
  it("lists upcoming bookings in campus time with a link to the room's week", async () => {
    navigation.pathname = "/bookings";
    await renderWithAuth(<MyBookings now={NOW} />, {
      user: STUDENT,
      routes: (f) => f.on("GET /api/bookings/mine?scope=upcoming", { status: 200, body: [booking()] }),
    });

    const item = await screen.findByRole("listitem", { name: /Study group/ });
    expect(item).toHaveTextContent("Tuesday, 2 March 2027, 10:00–11:30");
    expect(within(item).getByRole("link", { name: "S-101" })).toHaveAttribute("href", "/rooms/1?week=2027-03-02");
    expect(item).toHaveTextContent("4 people");
    expect(screen.getByRole("link", { name: "Upcoming" })).toHaveAttribute("aria-current", "page");
  });

  it("marks a booking that is running now", async () => {
    await renderWithAuth(<MyBookings now={new Date("2027-03-02T09:30:00Z")} />, {
      user: STUDENT,
      routes: (f) => f.on("GET /api/bookings/mine?scope=upcoming", { status: 200, body: [booking()] }),
    });
    expect(await screen.findByText("In progress")).toBeInTheDocument();
  });

  it("cancels after a confirmation and reloads the list", async () => {
    setCookie("XSRF-TOKEN", "t");
    const { fetch } = await renderWithAuth(<MyBookings now={NOW} />, {
      user: STUDENT,
      routes: (f) =>
        f
          .on("GET /api/bookings/mine?scope=upcoming", { status: 200, body: [booking()] })
          .on("GET /api/bookings/mine?scope=upcoming", { status: 200, body: [] })
          .on("DELETE /api/bookings/1", { status: 204 }),
    });
    const user = userEvent.setup();

    await user.click(await screen.findByRole("button", { name: "Cancel booking" }));
    expect(fetch.calls.some((c) => c.method === "DELETE")).toBe(false); // nothing happens without confirming
    await user.click(within(screen.getByRole("group", { name: "Cancel this booking?" })).getByRole("button", { name: "Yes, cancel" }));

    expect(await screen.findByRole("status")).toHaveTextContent('Cancelled "Study group" in S-101.');
    expect(await screen.findByText(/No upcoming bookings/)).toBeInTheDocument();
  });

  it("can back out of cancelling", async () => {
    const { fetch } = await renderWithAuth(<MyBookings now={NOW} />, {
      user: STUDENT,
      routes: (f) => f.on("GET /api/bookings/mine?scope=upcoming", { status: 200, body: [booking()] }),
    });
    const user = userEvent.setup();

    await user.click(await screen.findByRole("button", { name: "Cancel booking" }));
    await user.click(screen.getByRole("button", { name: "Keep" }));

    expect(screen.getByRole("button", { name: "Cancel booking" })).toBeInTheDocument();
    expect(fetch.calls.some((c) => c.method === "DELETE")).toBe(false);
  });

  it("shows why a cancel failed", async () => {
    setCookie("XSRF-TOKEN", "t");
    await renderWithAuth(<MyBookings now={NOW} />, {
      user: STUDENT,
      routes: (f) =>
        f
          .on("GET /api/bookings/mine?scope=upcoming", { status: 200, body: [booking()] })
          .on("DELETE /api/bookings/1", problem(422, "BOOKING_ALREADY_ENDED", "Bookings that have ended cannot be cancelled")),
    });
    const user = userEvent.setup();

    await user.click(await screen.findByRole("button", { name: "Cancel booking" }));
    await user.click(screen.getByRole("button", { name: "Yes, cancel" }));

    expect(await screen.findByRole("alert")).toHaveTextContent("Bookings that have ended cannot be cancelled");
  });

  it("shows past and cancelled bookings without a cancel button", async () => {
    navigation.pathname = "/bookings";
    navigation.searchParams = new URLSearchParams("scope=past");
    await renderWithAuth(<MyBookings now={NOW} />, {
      user: STUDENT,
      routes: (f) =>
        f.on("GET /api/bookings/mine?scope=past", {
          status: 200,
          body: [booking({ status: "CANCELLED", cancelledAt: "2027-03-01T08:00:00Z" })],
        }),
    });

    expect(await screen.findByText("Cancelled")).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Cancel booking" })).not.toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Past & cancelled" })).toHaveAttribute("aria-current", "page");
    expect(screen.getByRole("link", { name: "Upcoming" })).toHaveAttribute("href", "/bookings");
  });

  it("points to the search when there is nothing upcoming", async () => {
    await renderWithAuth(<MyBookings now={NOW} />, {
      user: STUDENT,
      routes: (f) => f.on("GET /api/bookings/mine?scope=upcoming", { status: 200, body: [] }),
    });
    expect(await screen.findByRole("link", { name: "Find a room" })).toHaveAttribute("href", "/");
    await waitFor(() => expect(screen.queryByText("Loading…")).not.toBeInTheDocument());
  });
});
