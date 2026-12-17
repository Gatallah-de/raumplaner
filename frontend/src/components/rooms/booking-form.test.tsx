import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";
import { BookingForm } from "./booking-form";
import { problem, setCookie } from "@/test/fetch-mock";
import { renderWithConfig } from "@/test/render";
import { SEMINAR } from "@/test/fixtures";

async function renderForm(defaults = { date: "2027-03-28", from: "10:00", to: "11:30" }) {
  setCookie("XSRF-TOKEN", "t");
  const onBooked = vi.fn();
  const { fetch } = await renderWithConfig(<BookingForm room={SEMINAR} defaults={defaults} onBooked={onBooked} />);
  return { fetch, onBooked };
}

async function submit(title = "Study group", attendees?: string) {
  const user = userEvent.setup();
  await user.type(screen.getByLabelText("Title"), title);
  if (attendees) {
    await user.clear(screen.getByLabelText("People (including you)"));
    await user.type(screen.getByLabelText("People (including you)"), attendees);
  }
  await user.click(screen.getByRole("button", { name: "Book" }));
}

describe("BookingForm", () => {
  it("sends campus times as UTC, also on the day of the daylight-saving switch", async () => {
    const { fetch, onBooked } = await renderForm();
    const created = { id: 5, room: SEMINAR, title: "Study group", attendees: 4, start: "2027-03-28T08:00:00Z", end: "2027-03-28T09:30:00Z", status: "ACTIVE" };
    fetch.on("POST /api/bookings", { status: 201, body: created });

    await submit("Study group", "4");

    await waitFor(() => expect(onBooked).toHaveBeenCalledWith(created));
    const sent = JSON.parse(fetch.calls.find((c) => c.path === "/api/bookings")!.init.body as string);
    expect(sent).toEqual({ roomId: 1, title: "Study group", attendees: 4, start: "2027-03-28T08:00:00.000Z", end: "2027-03-28T09:30:00.000Z" });
    expect(screen.getByLabelText("Title")).toHaveValue("");
  });

  it("offers only times on the 15-minute grid within opening hours", async () => {
    await renderForm();
    const options = Array.from((screen.getByLabelText("From") as HTMLSelectElement).options).map((o) => o.value);
    expect(options[0]).toBe("07:00");
    expect(options[1]).toBe("07:15");
    expect(options.at(-1)).toBe("21:45");
    expect(screen.getByLabelText("From")).toHaveValue("10:00");
    expect(screen.getByLabelText("To")).toHaveValue("11:30");
  });

  it("explains a conflict and links to rooms that are free at that time", async () => {
    const { fetch, onBooked } = await renderForm();
    fetch.on("POST /api/bookings", problem(409, "BOOKING_CONFLICT", "Room S-101 is already booked during this time"));

    await submit();

    expect(await screen.findByRole("alert")).toHaveTextContent("Room S-101 is already booked during this time");
    expect(screen.getByRole("link", { name: "Find another room that is free at this time" })).toHaveAttribute(
      "href",
      "/?date=2027-03-28&from=10%3A00&to=11%3A30",
    );
    expect(onBooked).not.toHaveBeenCalled();
    expect(screen.getByLabelText("Title")).toHaveValue("Study group"); // nothing typed is lost
  });

  it.each([
    ["WEEKLY_LIMIT_REACHED", 422, "You can have at most 5 bookings per week"],
    ["BOOKING_IN_PAST", 422, "Bookings cannot start in the past"],
    ["ROOM_TYPE_NOT_ALLOWED", 422, "Students can only book seminar rooms"],
  ])("shows the backend's message for %s", async (code, status, message) => {
    const { fetch } = await renderForm();
    fetch.on("POST /api/bookings", problem(status, code, message));

    await submit();

    expect(await screen.findByRole("alert")).toHaveTextContent(message);
    expect(screen.queryByRole("link", { name: /Find another room/ })).not.toBeInTheDocument();
  });

  it("shows field errors at their fields, with start/end at From/To", async () => {
    const { fetch } = await renderForm();
    fetch.on(
      "POST /api/bookings",
      problem(400, "VALIDATION_FAILED", "Request validation failed", [
        { field: "end", message: "must be after start" },
        { field: "title", message: "size must be between 0 and 200" },
      ]),
    );

    await submit();

    await waitFor(() => expect(screen.getByLabelText("To")).toHaveAccessibleDescription("must be after start"));
    expect(screen.getByLabelText("Title")).toHaveAccessibleDescription("size must be between 0 and 200");
    expect(screen.getByLabelText("From")).not.toHaveAttribute("aria-invalid");
  });
});
