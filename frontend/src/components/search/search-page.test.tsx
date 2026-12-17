import { screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import { SearchPage } from "./search-page";
import { problem } from "@/test/fetch-mock";
import { EQUIPMENT, LECTURE_HALL, SEMINAR } from "@/test/fixtures";
import { navigation } from "@/test/navigation-mock";
import { STAFF, STUDENT, renderWithAuth } from "@/test/render";
import type { User } from "@/lib/auth";

async function renderSearch(user: User, query: string, rooms = [SEMINAR, LECTURE_HALL]) {
  navigation.searchParams = new URLSearchParams(query);
  return await renderWithAuth(<SearchPage />, {
    user,
    routes: (fetch) =>
      fetch
        .on("GET /api/equipment", { status: 200, body: EQUIPMENT })
        .on(query ? `GET /api/rooms?${query}` : "GET /api/rooms", { status: 200, body: rooms }),
  });
}

describe("SearchPage", () => {
  it("searches with the filters from the URL and shows them in the form", async () => {
    await renderSearch(STAFF, "date=2027-03-02&from=10%3A00&to=11%3A30&minCapacity=10&equipment=PROJECTOR");

    expect(await screen.findByText("2 rooms free on Tue 2 Mar, 10:00–11:30")).toBeInTheDocument();
    expect(screen.getByLabelText("Date")).toHaveValue("2027-03-02");
    expect(screen.getByLabelText("From")).toHaveValue("10:00");
    expect(screen.getByLabelText("To")).toHaveValue("11:30");
    expect(screen.getByLabelText("People")).toHaveValue(10);
    expect(await screen.findByRole("checkbox", { name: "Projector" })).toBeChecked();
    expect(screen.getByRole("checkbox", { name: "Whiteboard" })).not.toBeChecked();
  });

  it("puts the chosen filters into the URL", async () => {
    await renderSearch(STAFF, "");
    const user = userEvent.setup();
    await screen.findByText("2 rooms");

    await user.type(screen.getByLabelText("Date"), "2027-03-02");
    await user.selectOptions(screen.getByLabelText("From"), "10:00");
    await user.selectOptions(screen.getByLabelText("To"), "11:00");
    await user.selectOptions(screen.getByLabelText("Room type"), "SEMINAR");
    await user.click(await screen.findByRole("checkbox", { name: "Whiteboard" }));
    await user.click(screen.getByRole("checkbox", { name: "Projector" }));
    await user.click(screen.getByRole("button", { name: "Search" }));

    expect(navigation.router.replace).toHaveBeenCalledWith(
      "/?date=2027-03-02&from=10%3A00&to=11%3A00&type=SEMINAR&equipment=WHITEBOARD%2CPROJECTOR",
    );
  });

  it("clears all filters", async () => {
    await renderSearch(STAFF, "minCapacity=10");
    await screen.findByText("2 rooms");
    await userEvent.click(screen.getByRole("button", { name: "Clear filters" }));
    expect(navigation.router.replace).toHaveBeenCalledWith("/");
  });

  it("links each room to its week, carrying the searched time", async () => {
    await renderSearch(STAFF, "date=2027-03-02&from=10%3A00&to=11%3A30");
    const link = await screen.findByRole("link", { name: "Book this room S-101" });
    expect(link).toHaveAttribute("href", "/rooms/1?date=2027-03-02&from=10%3A00&to=11%3A30");
  });

  it("tells students up front which rooms they cannot book", async () => {
    await renderSearch(STUDENT, "");
    const lecture = (await screen.findByRole("heading", { name: "L-001" })).closest("li")!;
    expect(within(lecture).getByText("Students can book seminar rooms only")).toBeInTheDocument();
    expect(within(lecture).getByRole("link", { name: "View week L-001" })).toBeInTheDocument();

    const seminar = screen.getByRole("heading", { name: "S-101" }).closest("li")!;
    expect(within(seminar).queryByText("Students can book seminar rooms only")).not.toBeInTheDocument();
    expect(within(seminar).getByText("2× Whiteboard, Projector")).toBeInTheDocument();
  });

  it("shows backend validation errors at the right filter", async () => {
    navigation.searchParams = new URLSearchParams("date=2027-03-02&from=11%3A00&to=10%3A00");
    await renderWithAuth(<SearchPage />, {
      user: STAFF,
      routes: (fetch) =>
        fetch
          .on("GET /api/equipment", { status: 200, body: EQUIPMENT })
          .on(
            "GET /api/rooms?date=2027-03-02&from=11%3A00&to=10%3A00",
            problem(400, "VALIDATION_FAILED", "Request validation failed", [{ field: "to", message: "must be after from" }]),
          ),
    });

    await waitFor(() => expect(screen.getByLabelText("To")).toHaveAccessibleDescription("must be after from"));
    expect(screen.getByRole("alert")).toHaveTextContent("Please correct the highlighted fields.");
  });

  it("says so when nothing matches", async () => {
    await renderSearch(STAFF, "minCapacity=500", []);
    expect(await screen.findByText(/No room matches these filters/)).toBeInTheDocument();
  });
});
