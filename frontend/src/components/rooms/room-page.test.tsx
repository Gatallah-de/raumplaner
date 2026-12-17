import { screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import { RoomPage } from "./room-page";
import { problem, setCookie } from "@/test/fetch-mock";
import { LECTURE_HALL, SEMINAR, week } from "@/test/fixtures";
import { navigation } from "@/test/navigation-mock";
import { ADMIN, STAFF, STUDENT, renderWithAuth } from "@/test/render";

function weekCalls(calls: { method: string; path: string }[]) {
  return calls.filter((c) => c.path.startsWith("/api/rooms/1/week")).map((c) => c.path);
}

describe("RoomPage", () => {
  it("shows the week of the searched day with the form prefilled", async () => {
    navigation.pathname = "/rooms/1";
    navigation.searchParams = new URLSearchParams("date=2027-03-02&from=12:00&to=13:00");
    await renderWithAuth(<RoomPage roomId={1} />, {
      user: STAFF,
      routes: (fetch) =>
        fetch.on("GET /api/rooms/1/week?start=2027-03-02", { status: 200, body: week() }),
    });

    expect(await screen.findByRole("heading", { name: "S-101" })).toBeInTheDocument();
    expect(screen.getByRole("heading", { name: /Week of Mon 1 Mar – Sun 7 Mar/ })).toBeInTheDocument();
    expect(screen.getByLabelText("Date")).toHaveValue("2027-03-02");
    expect(screen.getByLabelText("From")).toHaveValue("12:00");
    expect(screen.getByLabelText("To")).toHaveValue("13:00");
  });

  it("moves between weeks and keeps the week in the URL", async () => {
    navigation.pathname = "/rooms/1";
    navigation.searchParams = new URLSearchParams("week=2027-03-01");
    await renderWithAuth(<RoomPage roomId={1} />, {
      user: STAFF,
      routes: (fetch) =>
        fetch
      .on("GET /api/rooms/1/week?start=2027-03-01", { status: 200, body: week() })
      .on("GET /api/rooms/1/week?start=2027-03-08", { status: 200, body: week({ weekStart: "2027-03-08", weekEnd: "2027-03-14", bookings: [] }) }),
    });

    await userEvent.click(await screen.findByRole("button", { name: "Next week →" }));

    expect(await screen.findByRole("heading", { name: /Week of Mon 8 Mar – Sun 14 Mar/ })).toBeInTheDocument();
    expect(navigation.router.replace).toHaveBeenCalledWith("/rooms/1?week=2027-03-08", { scroll: false });
  });

  it("picking a free hour fills in the form", async () => {
    navigation.searchParams = new URLSearchParams("week=2027-03-01");
    await renderWithAuth(<RoomPage roomId={1} />, {
      user: STAFF,
      routes: (fetch) =>
        fetch.on("GET /api/rooms/1/week?start=2027-03-01", { status: 200, body: week() }),
    });

    await userEvent.click(await screen.findByRole("button", { name: "Book Thu 4 Mar, 14:00–15:00" }));

    expect(screen.getByLabelText("Date")).toHaveValue("2027-03-04");
    expect(screen.getByLabelText("From")).toHaveValue("14:00");
    expect(screen.getByLabelText("To")).toHaveValue("15:00");
    expect(screen.getByLabelText("Title")).toHaveFocus();
  });

  it("confirms a booking and reloads the week", async () => {
    setCookie("XSRF-TOKEN", "t");
    navigation.searchParams = new URLSearchParams("date=2027-03-04&from=14:00&to=15:00");
    const { fetch } = await renderWithAuth(<RoomPage roomId={1} />, {
      user: STAFF,
      routes: (fetch) =>
        fetch
      .on("GET /api/rooms/1/week?start=2027-03-04", { status: 200, body: week() })
      .on("POST /api/bookings", {
        status: 201,
        body: { id: 9, room: SEMINAR, title: "Seminar", attendees: 1, start: "2027-03-04T13:00:00Z", end: "2027-03-04T14:00:00Z", status: "ACTIVE" },
      }),
    });
    const user = userEvent.setup();

    await user.type(await screen.findByLabelText("Title"), "Seminar");
    await user.click(screen.getByRole("button", { name: "Book" }));

    expect(await screen.findByText(/Booked S-101 on Thu 4 Mar, 14:00–15:00/)).toBeInTheDocument();
    await waitFor(() => expect(weekCalls(fetch.calls)).toHaveLength(2));
  });

  it("shows students a lecture hall's week but no booking form", async () => {
    await renderWithAuth(<RoomPage roomId={1} />, {
      user: STUDENT,
      routes: (fetch) =>
        fetch.on("GET /api/rooms/1/week", { status: 200, body: week({ room: LECTURE_HALL }) }),
    });

    expect(await screen.findByText(/Students can book seminar rooms only/)).toBeInTheDocument();
    expect(screen.queryByRole("form", { name: /Book/ })).not.toBeInTheDocument();
    expect(screen.queryByRole("button", { name: /^Book / })).not.toBeInTheDocument();
  });

  it("explains a room that does not exist", async () => {
    await renderWithAuth(<RoomPage roomId={1} />, {
      user: STAFF,
      routes: (fetch) =>
        fetch.on("GET /api/rooms/1/week", problem(404, "ROOM_NOT_FOUND", "Room 1 does not exist")),
    });

    expect(await screen.findByRole("alert")).toHaveTextContent("This room does not exist or is no longer available.");
    expect(screen.getByRole("link", { name: "Back to the room search" })).toHaveAttribute("href", "/");
  });

  it("lets users cancel their own bookings of the shown week", async () => {
    setCookie("XSRF-TOKEN", "t");
    navigation.searchParams = new URLSearchParams("week=2027-03-01");
    const { fetch } = await renderWithAuth(<RoomPage roomId={1} />, {
      user: STAFF,
      routes: (f) =>
        f
          .on("GET /api/rooms/1/week?start=2027-03-01", { status: 200, body: week() })
          .on("DELETE /api/bookings/10", { status: 204 }),
    });
    const user = userEvent.setup();

    // Only the own booking (with an id) is listed, not the other person's.
    const list = await screen.findByRole("region", { name: "Your bookings this week" });
    expect(within(list).getAllByRole("listitem")).toHaveLength(1);
    await user.click(within(list).getByRole("button", { name: "Cancel" }));
    await user.click(within(list).getByRole("button", { name: "Yes, cancel" }));

    expect(await screen.findByText("Cancelled Study group.")).toBeInTheDocument();
    await waitFor(() => expect(weekCalls(fetch.calls)).toHaveLength(2));
  });

  it("shows admins every booking of the week with who booked it", async () => {
    await renderWithAuth(<RoomPage roomId={1} />, {
      user: ADMIN,
      routes: (f) =>
        f.on("GET /api/rooms/1/week", {
          status: 200,
          body: week({
            bookings: [
              { id: 10, start: "2027-03-02T09:00:00Z", end: "2027-03-02T10:00:00Z", mine: false, title: "Study group", bookedBy: "Sam Student" },
              { id: 11, start: "2027-03-03T11:00:00Z", end: "2027-03-03T12:00:00Z", mine: false, title: "Exam board", bookedBy: "Sophie Staff" },
            ],
          }),
        }),
    });

    const list = await screen.findByRole("region", { name: "Bookings this week" });
    expect(within(list).getByRole("listitem", { name: "Tue 2 Mar, 10:00–11:00 · Study group · Sam Student" })).toBeInTheDocument();
    expect(within(list).getByRole("listitem", { name: "Wed 3 Mar, 12:00–13:00 · Exam board · Sophie Staff" })).toBeInTheDocument();
  });
});
