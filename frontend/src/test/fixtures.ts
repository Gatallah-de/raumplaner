import type { Booking } from "@/lib/bookings";
import type { Room, WeekView } from "@/lib/rooms";

export const SEMINAR: Room = {
  id: 1,
  name: "S-101",
  building: "Main",
  capacity: 12,
  type: "SEMINAR",
  active: true,
  equipment: [
    { code: "WHITEBOARD", name: "Whiteboard", quantity: 2 },
    { code: "PROJECTOR", name: "Projector", quantity: 1 },
  ],
};

export const LECTURE_HALL: Room = { id: 2, name: "L-001", building: "Main", capacity: 200, type: "LECTURE", active: true, equipment: [] };

export const EQUIPMENT = [
  { code: "PROJECTOR", name: "Projector" },
  { code: "WHITEBOARD", name: "Whiteboard" },
];

/** Week of Monday 1 March 2027 (CET, UTC+1). */
export function week(overrides: Partial<WeekView> = {}): WeekView {
  return {
    room: SEMINAR,
    weekStart: "2027-03-01",
    weekEnd: "2027-03-07",
    bookings: [
      { id: 10, start: "2027-03-02T09:00:00Z", end: "2027-03-02T10:00:00Z", mine: true, title: "Study group", bookedBy: "Sam Student" },
      { id: null, start: "2027-03-03T11:00:00Z", end: "2027-03-03T12:30:00Z", mine: false, title: null, bookedBy: null },
    ],
    ...overrides,
  };
}

export function booking(overrides: Partial<Booking> = {}): Booking {
  return {
    id: 1,
    room: { id: 1, name: "S-101", building: "Main" },
    title: "Study group",
    attendees: 4,
    start: "2027-03-02T09:00:00Z",
    end: "2027-03-02T10:30:00Z",
    status: "ACTIVE",
    createdAt: "2027-03-01T07:00:00Z",
    cancelledAt: null,
    ...overrides,
  };
}
