"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { usePathname, useRouter, useSearchParams } from "next/navigation";
import { useAuth } from "@/components/auth-provider";
import { useCampusConfig } from "@/components/config-provider";
import { FormError } from "@/components/form";
import { canBook } from "@/components/search/room-list";
import { BookingForm } from "./booking-form";
import type { BookingDefaults } from "./booking-form";
import { WeekBookings } from "./week-bookings";
import { WeekView } from "./week-view";
import { ApiError } from "@/lib/api";
import type { Booking } from "@/lib/bookings";
import type { WeekView as WeekViewData } from "@/lib/rooms";
import { ROOM_TYPE_LABELS, fetchWeek } from "@/lib/rooms";
import { addDays, formatDay, toCampus, todayOnCampus } from "@/lib/time";

type Loaded = { key: string; view: WeekViewData | null; error: unknown };

/**
 * One room: its week and the booking form. ?week= picks the week (any day of it); ?date, ?from
 * and ?to prefill the form, e.g. when coming from the search.
 */
export function RoomPage({ roomId }: { roomId: number }) {
  const auth = useAuth();
  const { timeZone } = useCampusConfig();
  const router = useRouter();
  const pathname = usePathname();
  const params = useSearchParams();

  const [week, setWeek] = useState<string | null>(params.get("week") ?? params.get("date"));
  const [defaults, setDefaults] = useState<BookingDefaults & { picked: boolean }>({
    date: params.get("date") ?? todayOnCampus(timeZone),
    from: params.get("from") ?? "",
    to: params.get("to") ?? "",
    picked: false,
  });
  const [reloads, setReloads] = useState(0);
  const [loaded, setLoaded] = useState<Loaded | null>(null);
  const [booked, setBooked] = useState<Booking | null>(null);
  const [cancelMessage, setCancelMessage] = useState<string | null>(null);
  const [cancelError, setCancelError] = useState<unknown>(null);

  const key = `${roomId}|${week ?? ""}|${reloads}`;
  useEffect(() => {
    const controller = new AbortController();
    fetchWeek(roomId, week, controller.signal)
      .then((view) => setLoaded({ key, view, error: null }))
      .catch((error: unknown) => {
        if (!controller.signal.aborted) {
          setLoaded({ key, view: null, error });
        }
      });
    return () => controller.abort();
  }, [roomId, week, key]);

  // While the next week loads, keep showing the previous one instead of flashing a spinner.
  const view = loaded?.view ?? null;
  const loading = loaded?.key !== key;

  function showWeek(start: string) {
    setWeek(start);
    router.replace(`${pathname}?week=${start}`, { scroll: false });
  }

  function handleBooked(booking: Booking) {
    setBooked(booking);
    const bookedDate = toCampus(booking.start, timeZone).date;
    if (view && (bookedDate < view.weekStart || bookedDate > view.weekEnd)) {
      showWeek(bookedDate);
    } else {
      setReloads((n) => n + 1);
    }
  }

  if (loaded?.error && !view) {
    const notFound = loaded.error instanceof ApiError && loaded.error.code === "ROOM_NOT_FOUND";
    return (
      <div className="flex flex-col gap-3">
        <FormError error={notFound ? new ApiError(404, "ROOM_NOT_FOUND", "This room does not exist or is no longer available.") : loaded.error} />
        <Link href="/" className="underline">
          Back to the room search
        </Link>
      </div>
    );
  }
  if (!view) {
    return (
      <p role="status" className="text-zinc-500">
        Loading…
      </p>
    );
  }

  const { room } = view;
  const bookable = auth.status === "authenticated" && canBook(auth.user.role, room) && room.active;
  const thisWeek = todayOnCampus(timeZone);

  return (
    <div className="flex flex-col gap-6">
      <div>
        <h1 className="text-2xl font-semibold tracking-tight">{room.name}</h1>
        <p className="text-zinc-600 dark:text-zinc-400">
          {ROOM_TYPE_LABELS[room.type]} · {room.building} · up to {room.capacity} people
          {room.equipment.length > 0 && ` · ${room.equipment.map((e) => e.name).join(", ")}`}
        </p>
        {!room.active && <p className="mt-2 text-amber-700 dark:text-amber-400">This room is deactivated and cannot be booked.</p>}
      </div>

      <div className="grid gap-8 lg:grid-cols-[1fr_18rem]">
        <section aria-labelledby="week-heading" className="flex flex-col gap-3">
          <div className="flex flex-wrap items-center gap-2">
            <h2 id="week-heading" className="mr-auto font-semibold">
              Week of {formatDay(view.weekStart)} – {formatDay(view.weekEnd)}
              {loading && <span className="ml-2 text-sm font-normal text-zinc-500">(updating…)</span>}
            </h2>
            <button type="button" className="rounded border border-zinc-300 px-2 py-1 text-sm dark:border-zinc-700" onClick={() => showWeek(addDays(view.weekStart, -7))}>
              ← Previous week
            </button>
            <button type="button" className="rounded border border-zinc-300 px-2 py-1 text-sm dark:border-zinc-700" onClick={() => showWeek(thisWeek)}>
              This week
            </button>
            <button type="button" className="rounded border border-zinc-300 px-2 py-1 text-sm dark:border-zinc-700" onClick={() => showWeek(addDays(view.weekStart, 7))}>
              Next week →
            </button>
          </div>
          <WeekView view={view} onSelect={bookable ? (s) => setDefaults({ ...s, picked: true }) : undefined} />
          <p className="text-xs text-zinc-500">Times are campus time ({timeZone}). Other people&apos;s bookings only show as &quot;Booked&quot;.</p>
          {cancelMessage && (
            <p role="status" className="text-sm text-green-800 dark:text-green-300">
              {cancelMessage}
            </p>
          )}
          <FormError error={cancelError} />
          <WeekBookings
            slots={view.bookings}
            isAdmin={auth.status === "authenticated" && auth.user.role === "ADMIN"}
            onCancelled={(slot) => {
              setCancelError(null);
              setCancelMessage(`Cancelled ${slot.title ?? "the booking"}.`);
              setReloads((n) => n + 1);
            }}
            onError={(e) => {
              setCancelMessage(null);
              setCancelError(e);
            }}
          />
        </section>

        <aside aria-labelledby="book-heading" className="flex flex-col gap-3">
          <h2 id="book-heading" className="font-semibold">
            Book this room
          </h2>
          {booked && (
            <div role="status" className="rounded border border-green-300 bg-green-50 px-3 py-2 text-sm text-green-900 dark:border-green-800 dark:bg-green-950 dark:text-green-100">
              Booked {booked.room.name} on {formatDay(toCampus(booked.start, timeZone).date)}, {toCampus(booked.start, timeZone).time}–{toCampus(booked.end, timeZone).time}.{" "}
              <Link href="/bookings" className="underline">
                My bookings
              </Link>
            </div>
          )}
          {bookable ? (
            <BookingForm
              // A new key resets the form to the slot picked in the week view.
              key={`${defaults.date}|${defaults.from}|${defaults.to}`}
              room={room}
              defaults={defaults}
              autoFocus={defaults.picked}
              onBooked={handleBooked}
            />
          ) : (
            room.active && <p className="text-sm text-amber-700 dark:text-amber-400">Students can book seminar rooms only. You can still see when this room is free.</p>
          )}
        </aside>
      </div>
    </div>
  );
}
