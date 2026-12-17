import { screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";
import { WeekView } from "./week-view";
import { week } from "@/test/fixtures";
import { renderWithConfig } from "@/test/render";

/** Monday 1 March 2027, 08:00 campus time. */
const NOW = new Date("2027-03-01T07:00:00Z");

describe("WeekView", () => {
  it("shows each booking on its campus day and time", async () => {
    await renderWithConfig(<WeekView view={week()} now={NOW} onSelect={() => undefined} />);

    const tuesday = screen.getByRole("region", { name: "Tue 2 Mar" });
    expect(within(tuesday).getByText("10:00–11:00")).toBeInTheDocument();
    expect(within(tuesday).getByText("Study group (you)")).toBeInTheDocument();

    const wednesday = screen.getByRole("region", { name: "Wed 3 Mar" });
    expect(within(wednesday).getByText("12:00–13:30")).toBeInTheDocument();
    expect(within(wednesday).getByText("Booked")).toBeInTheDocument();
  });

  it("shows titles and names of other people's bookings when the backend sends them (admins)", async () => {
    const view = week({
      bookings: [{ id: 3, start: "2027-03-02T09:00:00Z", end: "2027-03-02T10:00:00Z", mine: false, title: "Exam board", bookedBy: "Sophie Staff" }],
    });
    await renderWithConfig(<WeekView view={view} now={NOW} />);
    expect(screen.getByText("Exam board · Sophie Staff")).toBeInTheDocument();
  });

  it("offers free future hours, not past or booked ones", async () => {
    const onSelect = vi.fn();
    await renderWithConfig(<WeekView view={week()} now={NOW} onSelect={onSelect} />);

    expect(screen.queryByRole("button", { name: "Book Mon 1 Mar, 07:00–08:00" })).not.toBeInTheDocument(); // past
    expect(screen.getByRole("button", { name: "Book Mon 1 Mar, 08:00–09:00" })).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Book Tue 2 Mar, 10:00–11:00" })).not.toBeInTheDocument(); // booked
    expect(screen.queryByRole("button", { name: "Book Wed 3 Mar, 13:00–14:00" })).not.toBeInTheDocument(); // until 13:30
    expect(screen.getByRole("button", { name: "Book Sun 7 Mar, 21:00–22:00" })).toBeInTheDocument();

    await userEvent.click(screen.getByRole("button", { name: "Book Thu 4 Mar, 14:00–15:00" }));
    expect(onSelect).toHaveBeenCalledWith({ date: "2027-03-04", from: "14:00", to: "15:00" });
  });

  it("is read-only without onSelect", async () => {
    await renderWithConfig(<WeekView view={week()} now={NOW} />);
    expect(screen.queryAllByRole("button")).toHaveLength(0);
  });

  it("places bookings by campus time in a week with a daylight-saving switch", async () => {
    const view = week({
      weekStart: "2027-03-22",
      weekEnd: "2027-03-28",
      bookings: [
        // Saturday 10:00 CET and Sunday 10:00 CEST: different UTC hours, same campus time.
        { id: 1, start: "2027-03-27T09:00:00Z", end: "2027-03-27T10:00:00Z", mine: true, title: "Saturday", bookedBy: null },
        { id: 2, start: "2027-03-28T08:00:00Z", end: "2027-03-28T09:00:00Z", mine: true, title: "Sunday", bookedBy: null },
      ],
    });
    await renderWithConfig(<WeekView view={view} now={NOW} />);

    expect(within(screen.getByRole("region", { name: "Sat 27 Mar" })).getByText("10:00–11:00")).toBeInTheDocument();
    expect(within(screen.getByRole("region", { name: "Sun 28 Mar" })).getByText("10:00–11:00")).toBeInTheDocument();
  });
});
