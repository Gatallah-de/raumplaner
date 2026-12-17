"use client";

import { useCampusConfig } from "@/components/config-provider";
import { ConfirmButton } from "@/components/bookings/confirm-button";
import { cancelBooking } from "@/lib/bookings";
import type { WeekSlot } from "@/lib/rooms";
import { formatDay, toCampus } from "@/lib/time";

/**
 * The bookings of the shown week that the viewer may cancel: their own, or all of them for admins
 * (the backend only sends ids for those). This is also how an admin clears a room's upcoming
 * bookings before deactivating it.
 */
export function WeekBookings({
  slots,
  isAdmin,
  now = new Date(),
  onCancelled,
  onError,
}: {
  slots: WeekSlot[];
  isAdmin: boolean;
  now?: Date;
  onCancelled: (slot: WeekSlot) => void;
  onError: (error: unknown) => void;
}) {
  const { timeZone } = useCampusConfig();
  const cancellable = slots.filter((s): s is WeekSlot & { id: number } => s.id !== null && new Date(s.end) > now);
  if (cancellable.length === 0) {
    return null;
  }
  return (
    <section aria-labelledby="week-bookings-heading" className="flex flex-col gap-2">
      <h3 id="week-bookings-heading" className="font-semibold">
        {isAdmin ? "Bookings this week" : "Your bookings this week"}
      </h3>
      <ul className="flex flex-col gap-2 text-sm">
        {cancellable.map((slot) => {
          const start = toCampus(slot.start, timeZone);
          const end = toCampus(slot.end, timeZone);
          const label = `${formatDay(start.date)}, ${start.time}–${end.time} · ${slot.title ?? "Booking"}${isAdmin && slot.bookedBy ? ` · ${slot.bookedBy}` : ""}`;
          return (
            <li key={slot.id} aria-label={label} className="flex flex-wrap items-center justify-between gap-2 rounded border border-zinc-200 px-3 py-2 dark:border-zinc-800">
              <span>{label}</span>
              <ConfirmButton
                label="Cancel"
                question="Cancel this booking?"
                confirmLabel="Yes, cancel"
                onConfirm={async () => {
                  await cancelBooking(slot.id);
                  onCancelled(slot);
                }}
                onError={onError}
              />
            </li>
          );
        })}
      </ul>
    </section>
  );
}
