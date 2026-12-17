import { api } from "./api";
import { campusToUtc } from "./time";

export type Booking = {
  id: number;
  room: { id: number; name: string; building: string };
  title: string;
  attendees: number;
  start: string;
  end: string;
  status: "ACTIVE" | "CANCELLED";
  createdAt: string;
  cancelledAt: string | null;
};

export type NewBooking = {
  roomId: number;
  title: string;
  attendees: number;
  /** Campus date and times, converted to UTC here. */
  date: string;
  from: string;
  to: string;
};

/** `zone` is the campus time zone from the config. */
export function createBooking(booking: NewBooking, zone: string): Promise<Booking> {
  return api<Booking>("/api/bookings", {
    method: "POST",
    body: {
      roomId: booking.roomId,
      title: booking.title,
      attendees: booking.attendees,
      start: campusToUtc(booking.date, booking.from, zone),
      end: campusToUtc(booking.date, booking.to, zone),
    },
  });
}

export type BookingScope = "upcoming" | "past";

/** Upcoming: active, not ended yet, soonest first. Past: ended or cancelled, newest first (max 100). */
export function fetchMyBookings(scope: BookingScope, signal?: AbortSignal): Promise<Booking[]> {
  return api<Booking[]>(`/api/bookings/mine?scope=${scope}`, { signal });
}

/** Owner or admin; the booking stays in the history as CANCELLED. */
export function cancelBooking(id: number): Promise<void> {
  return api(`/api/bookings/${id}`, { method: "DELETE" });
}
