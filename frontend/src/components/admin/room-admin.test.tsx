import { screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import { RoomAdmin } from "./room-admin";
import { problem, setCookie } from "@/test/fetch-mock";
import { EQUIPMENT, LECTURE_HALL, SEMINAR } from "@/test/fixtures";
import { ADMIN, renderWithAuth } from "@/test/render";

const INACTIVE = { ...LECTURE_HALL, active: false };

function body(call: { init: RequestInit }) {
  return JSON.parse(call.init.body as string);
}

async function renderAdmin(routes: Parameters<typeof renderWithAuth>[1]["routes"]) {
  setCookie("XSRF-TOKEN", "t");
  return renderWithAuth(<RoomAdmin />, {
    user: ADMIN,
    routes: (f) => {
      f.on("GET /api/equipment", { status: 200, body: EQUIPMENT });
      routes?.(f);
    },
  });
}

describe("RoomAdmin", () => {
  it("lists all rooms, deactivated ones included", async () => {
    await renderAdmin((f) => f.on("GET /api/admin/rooms", { status: 200, body: [INACTIVE, SEMINAR] }));

    const seminar = await screen.findByRole("row", { name: "S-101" });
    expect(seminar).toHaveTextContent("Seminar room");
    expect(seminar).toHaveTextContent("2× Whiteboard, Projector");
    expect(seminar).toHaveTextContent("Active");
    const lecture = screen.getByRole("row", { name: "L-001" });
    expect(lecture).toHaveTextContent("Deactivated");
    expect(within(lecture).getByRole("button", { name: "Reactivate" })).toBeInTheDocument();
  });

  it("creates a room with equipment and quantities", async () => {
    const { fetch } = await renderAdmin((f) =>
      f
        .on("GET /api/admin/rooms", { status: 200, body: [] })
        .on("POST /api/admin/rooms", { status: 201, body: { ...SEMINAR, id: 7, name: "S-202" } }),
    );
    const user = userEvent.setup();

    await user.click(await screen.findByRole("button", { name: "Add room" }));
    const form = screen.getByRole("form", { name: "New room" });
    await user.type(within(form).getByLabelText("Name"), "S-202");
    await user.type(within(form).getByLabelText("Building"), "Annex");
    await user.type(within(form).getByLabelText("Capacity"), "16");
    await user.selectOptions(within(form).getByLabelText("Type"), "LAB");
    await user.click(within(form).getByRole("checkbox", { name: "Projector" }));
    await user.click(within(form).getByRole("checkbox", { name: "Whiteboard" }));
    await user.clear(within(form).getByLabelText("Whiteboard quantity"));
    await user.type(within(form).getByLabelText("Whiteboard quantity"), "2");
    await user.click(within(form).getByRole("button", { name: "Create room" }));

    expect(await screen.findByRole("status")).toHaveTextContent("Created S-202.");
    expect(body(fetch.calls.find((c) => c.method === "POST")!)).toEqual({
      name: "S-202",
      building: "Annex",
      capacity: 16,
      type: "LAB",
      equipment: [
        { code: "PROJECTOR", quantity: 1 },
        { code: "WHITEBOARD", quantity: 2 },
      ],
    });
    expect(screen.queryByRole("form")).not.toBeInTheDocument();
  });

  it("edits a room, starting from its current values", async () => {
    const { fetch } = await renderAdmin((f) =>
      f
        .on("GET /api/admin/rooms", { status: 200, body: [SEMINAR] })
        .on("PUT /api/admin/rooms/1", { status: 200, body: { ...SEMINAR, capacity: 14 } }),
    );
    const user = userEvent.setup();

    await user.click(await screen.findByRole("button", { name: "Edit S-101" }));
    const form = screen.getByRole("form", { name: "Edit S-101" });
    expect(within(form).getByLabelText("Name")).toHaveValue("S-101");
    expect(within(form).getByLabelText("Whiteboard quantity")).toHaveValue(2);
    await user.clear(within(form).getByLabelText("Capacity"));
    await user.type(within(form).getByLabelText("Capacity"), "14");
    await user.click(within(form).getByRole("checkbox", { name: "Projector" })); // remove it
    await user.click(within(form).getByRole("button", { name: "Save changes" }));

    expect(await screen.findByRole("status")).toHaveTextContent("Saved S-101.");
    expect(body(fetch.calls.find((c) => c.method === "PUT")!)).toMatchObject({
      capacity: 14,
      equipment: [{ code: "WHITEBOARD", quantity: 2 }],
    });
  });

  it("shows a taken name at the name field and validation errors at theirs", async () => {
    await renderAdmin((f) =>
      f
        .on("GET /api/admin/rooms", { status: 200, body: [SEMINAR] })
        .on("POST /api/admin/rooms", problem(409, "ROOM_NAME_TAKEN", "A room named 's-101' already exists"))
        .on(
          "POST /api/admin/rooms",
          problem(400, "VALIDATION_FAILED", "Request validation failed", [
            { field: "capacity", message: "must be less than or equal to 2000" },
            { field: "equipment[0].code", message: "unknown equipment code 'TELEPORTER'" },
          ]),
        ),
    );
    const user = userEvent.setup();

    await user.click(await screen.findByRole("button", { name: "Add room" }));
    await user.type(screen.getByLabelText("Name"), "s-101");
    await user.type(screen.getByLabelText("Building"), "Main");
    await user.type(screen.getByLabelText("Capacity"), "10");
    await user.click(screen.getByRole("button", { name: "Create room" }));

    await waitFor(() => expect(screen.getByLabelText("Name")).toHaveAccessibleDescription("A room named 's-101' already exists"));
    expect(screen.queryByRole("alert")).not.toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Create room" }));
    await waitFor(() => expect(screen.getByLabelText("Capacity")).toHaveAccessibleDescription("must be less than or equal to 2000"));
    expect(screen.getByText("unknown equipment code 'TELEPORTER'")).toBeInTheDocument();
  });

  it("deactivates after confirmation", async () => {
    const { fetch } = await renderAdmin((f) =>
      f
        .on("GET /api/admin/rooms", { status: 200, body: [SEMINAR] })
        .on("GET /api/admin/rooms", { status: 200, body: [{ ...SEMINAR, active: false }] })
        .on("DELETE /api/admin/rooms/1", { status: 204 }),
    );
    const user = userEvent.setup();

    await user.click(await screen.findByRole("button", { name: "Deactivate" }));
    await user.click(screen.getByRole("button", { name: "Yes, deactivate" }));

    expect(await screen.findByRole("status")).toHaveTextContent("S-101 is deactivated");
    expect(await screen.findByText("Deactivated")).toBeInTheDocument();
    expect(fetch.calls.filter((c) => c.method === "DELETE")).toHaveLength(1);
  });

  it("explains why a room with upcoming bookings cannot be deactivated, and where to cancel them", async () => {
    await renderAdmin((f) =>
      f
        .on("GET /api/admin/rooms", { status: 200, body: [SEMINAR] })
        .on("DELETE /api/admin/rooms/1", problem(409, "ROOM_HAS_FUTURE_BOOKINGS", "Room S-101 has 2 upcoming booking(s); cancel them first")),
    );
    const user = userEvent.setup();

    await user.click(await screen.findByRole("button", { name: "Deactivate" }));
    await user.click(screen.getByRole("button", { name: "Yes, deactivate" }));

    expect(await screen.findByRole("alert")).toHaveTextContent("Room S-101 has 2 upcoming booking(s); cancel them first");
    expect(screen.getByRole("link", { name: "Open S-101 to see and cancel its bookings" })).toHaveAttribute("href", "/rooms/1");
  });

  it("reactivates", async () => {
    await renderAdmin((f) =>
      f
        .on("GET /api/admin/rooms", { status: 200, body: [INACTIVE] })
        .on("GET /api/admin/rooms", { status: 200, body: [LECTURE_HALL] })
        .on("POST /api/admin/rooms/2/reactivate", { status: 200, body: LECTURE_HALL }),
    );

    await userEvent.click(await screen.findByRole("button", { name: "Reactivate" }));

    expect(await screen.findByRole("status")).toHaveTextContent("L-001 is active again.");
    expect(await screen.findByRole("button", { name: "Deactivate" })).toBeInTheDocument();
  });
});
