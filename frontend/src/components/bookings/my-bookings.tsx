"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { usePathname, useSearchParams } from "next/navigation";
import { useCampusConfig } from "@/components/config-provider";
import { FormError } from "@/components/form";
import { ConfirmButton } from "./confirm-button";
import type { Booking, BookingScope } from "@/lib/bookings";
import { cancelBooking, fetchMyBookings } from "@/lib/bookings";
import { formatLongDay, toCampus } from "@/lib/time";

type Loaded = { key: string; bookings: Booking[] | null; error: unknown };

const TABS: { scope: BookingScope; label: string }[] = [
  { scope: "upcoming", label: "Upcoming" },
  { scope: "past", label: "Past & cancelled" },
];

/** The user's bookings, upcoming or past (?scope=past), with cancelling for upcoming ones. */
export function MyBookings({ now = new Date() }: { now?: Date }) {
  const { timeZone } = useCampusConfig();
  const pathname = usePathname();
  const scope: BookingScope = useSearchParams().get("scope") === "past" ? "past" : "upcoming";

  const [reloads, setReloads] = useState(0);
  const [loaded, setLoaded] = useState<Loaded | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const [error, setError] = useState<unknown>(null);

  const key = `${scope}|${reloads}`;
  useEffect(() => {
    const controller = new AbortController();
    fetchMyBookings(scope, controller.signal)
      .then((bookings) => setLoaded({ key, bookings, error: null }))
      .catch((e: unknown) => {
        if (!controller.signal.aborted) {
          setLoaded({ key, bookings: null, error: e });
        }
      });
    return () => controller.abort();
  }, [scope, key]);

  async function cancel(booking: Booking) {
    setError(null);
    setMessage(null);
    await cancelBooking(booking.id);
    setMessage(`Cancelled "${booking.title}" in ${booking.room.name}.`);
    setReloads((n) => n + 1);
  }

  function describe(b: Booking) {
    const start = toCampus(b.start, timeZone);
    const end = toCampus(b.end, timeZone);
    return { date: start.date, when: `${formatLongDay(start.date)}, ${start.time}–${end.time}` };
  }

  const current = loaded?.key === key ? loaded : null;
  // After a cancel the same list reloads; keep showing it meanwhile instead of "Loading…".
  const sameScope = loaded?.key.split("|")[0] === scope;
  const bookings = sameScope ? loaded.bookings : null;

  return (
    <div className="flex flex-col gap-4">
      <nav aria-label="Booking lists" className="flex gap-2 border-b border-zinc-200 dark:border-zinc-800">
        {TABS.map((tab) => (
          <Link
            key={tab.scope}
            href={tab.scope === "upcoming" ? pathname : `${pathname}?scope=past`}
            aria-current={tab.scope === scope ? "page" : undefined}
            onClick={() => {
              setMessage(null);
              setError(null);
            }}
            className="-mb-px border-b-2 border-transparent px-3 py-2 text-sm text-zinc-600 aria-[current=page]:border-zinc-900 aria-[current=page]:font-medium aria-[current=page]:text-zinc-950 dark:text-zinc-400 dark:aria-[current=page]:border-white dark:aria-[current=page]:text-white"
          >
            {tab.label}
          </Link>
        ))}
      </nav>

      {message && (
        <p role="status" className="rounded border border-green-300 bg-green-50 px-3 py-2 text-sm text-green-900 dark:border-green-800 dark:bg-green-950 dark:text-green-100">
          {message}
        </p>
      )}
      <FormError error={error ?? current?.error} />

      {!bookings && !current?.error && (
        <p role="status" className="text-zinc-500">
          Loading…
        </p>
      )}
      {bookings?.length === 0 && (
        <p className="rounded border border-dashed border-zinc-300 p-6 text-center text-zinc-600 dark:border-zinc-700 dark:text-zinc-400">
          {scope === "upcoming" ? (
            <>
              No upcoming bookings.{" "}
              <Link href="/" className="underline">
                Find a room
              </Link>
            </>
          ) : (
            "No past or cancelled bookings."
          )}
        </p>
      )}
      {bookings && bookings.length > 0 && (
        <ul className="flex flex-col gap-3" aria-label={scope === "upcoming" ? "Upcoming bookings" : "Past and cancelled bookings"}>
          {bookings.map((b) => {
            const { date, when } = describe(b);
            const running = b.status === "ACTIVE" && new Date(b.start) <= now && new Date(b.end) > now;
            return (
              <li key={b.id} aria-label={`${b.title}, ${b.room.name}, ${when}`} className="flex flex-wrap items-start justify-between gap-3 rounded border border-zinc-200 p-4 dark:border-zinc-800">
                <div className="flex flex-col gap-1">
                  <p className="font-medium">
                    {b.title}
                    {b.status === "CANCELLED" && <span className="ml-2 rounded bg-zinc-100 px-1.5 py-0.5 text-xs text-zinc-600 dark:bg-zinc-800 dark:text-zinc-300">Cancelled</span>}
                    {running && <span className="ml-2 rounded bg-sky-100 px-1.5 py-0.5 text-xs text-sky-900 dark:bg-sky-900 dark:text-sky-50">In progress</span>}
                  </p>
                  <p className="text-sm text-zinc-600 dark:text-zinc-400">{when}</p>
                  <p className="text-sm text-zinc-600 dark:text-zinc-400">
                    <Link href={`/rooms/${b.room.id}?week=${date}`} className="underline">
                      {b.room.name}
                    </Link>{" "}
                    · {b.room.building} · {b.attendees} {b.attendees === 1 ? "person" : "people"}
                  </p>
                </div>
                {scope === "upcoming" && b.status === "ACTIVE" && (
                  <ConfirmButton label="Cancel booking" question="Cancel this booking?" confirmLabel="Yes, cancel" onConfirm={() => cancel(b)} onError={setError} />
                )}
              </li>
            );
          })}
        </ul>
      )}
    </div>
  );
}
