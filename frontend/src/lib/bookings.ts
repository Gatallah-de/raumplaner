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

export function createBooking(booking: NewBooking): Promise<Booking> {
  return api<Booking>("/api/bookings", {
    method: "POST",
    body: {
      roomId: booking.roomId,
      title: booking.title,
      attendees: booking.attendees,
      start: campusToUtc(booking.date, booking.from),
      end: campusToUtc(booking.date, booking.to),
    },
  });
}
