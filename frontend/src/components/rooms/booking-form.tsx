"use client";

import { useState } from "react";
import type { FormEvent } from "react";
import Link from "next/link";
import { useCampusConfig } from "@/components/config-provider";
import { FormError, SelectField, SubmitButton, TextField, fieldError } from "@/components/form";
import { ApiError } from "@/lib/api";
import type { Booking } from "@/lib/bookings";
import { createBooking } from "@/lib/bookings";
import type { Room } from "@/lib/rooms";
import { timeSteps } from "@/lib/time";

export type BookingDefaults = { date: string; from: string; to: string };

/**
 * Books the room. Times are picked on the 15-minute grid within opening hours, so most rule
 * violations cannot happen; the rest (conflict, weekly limit, past, capacity) come from the backend
 * with a message that is shown as is.
 */
export function BookingForm({
  room,
  defaults,
  autoFocus = false,
  onBooked,
}: {
  room: Room;
  defaults: BookingDefaults;
  autoFocus?: boolean;
  onBooked: (booking: Booking) => void;
}) {
  const config = useCampusConfig();
  const steps = timeSteps(config.opensAt, config.closesAt, config.slotMinutes);
  const [date, setDate] = useState(defaults.date);
  const [from, setFrom] = useState(defaults.from || steps[0]);
  const [to, setTo] = useState(defaults.to || steps[4]);
  const [title, setTitle] = useState("");
  const [attendees, setAttendees] = useState("1");
  const [error, setError] = useState<unknown>(null);
  const [pending, setPending] = useState(false);

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setPending(true);
    setError(null);
    try {
      const booking = await createBooking({ roomId: room.id, title, attendees: Number(attendees), date, from, to }, config.timeZone);
      setTitle("");
      onBooked(booking);
    } catch (e) {
      setError(e);
    } finally {
      setPending(false);
    }
  }

  const conflict = error instanceof ApiError && error.code === "BOOKING_CONFLICT";

  return (
    <form onSubmit={handleSubmit} aria-label={`Book ${room.name}`} className="flex flex-col gap-4">
      <FormError error={error} />
      {conflict && (
        <p className="text-sm">
          <Link href={`/?${new URLSearchParams({ date, from, to })}`} className="underline">
            Find another room that is free at this time
          </Link>
        </p>
      )}
      <TextField label="Date" type="date" required value={date} onChange={(e) => setDate(e.target.value)} />
      <div className="grid grid-cols-2 gap-3">
        <SelectField label="From" value={from} onChange={(e) => setFrom(e.target.value)} error={fieldError(error, "start")}>
          {steps.slice(0, -1).map((t) => (
            <option key={t}>{t}</option>
          ))}
        </SelectField>
        <SelectField label="To" value={to} onChange={(e) => setTo(e.target.value)} error={fieldError(error, "end")}>
          {steps.slice(1).map((t) => (
            <option key={t}>{t}</option>
          ))}
        </SelectField>
      </div>
      <TextField
        label="Title"
        required
        maxLength={200}
        placeholder="e.g. Study group"
        autoFocus={autoFocus}
        value={title}
        onChange={(e) => setTitle(e.target.value)}
        error={fieldError(error, "title")}
      />
      <TextField
        label="People (including you)"
        type="number"
        min={1}
        max={room.capacity}
        required
        value={attendees}
        onChange={(e) => setAttendees(e.target.value)}
        error={fieldError(error, "attendees")}
      />
      {/* The backend names the times "start" and "end"; here they are the From and To fields. */}
      <SubmitButton pending={pending}>Book</SubmitButton>
    </form>
  );
}
