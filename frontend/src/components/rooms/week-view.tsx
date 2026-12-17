"use client";

import { useCampusConfig } from "@/components/config-provider";
import type { WeekSlot, WeekView as WeekViewData } from "@/lib/rooms";
import { addDays, campusToUtc, formatDay, minutesToTime, timeToMinutes, toCampus } from "@/lib/time";

const HOUR_PX = 48;

export type SlotSelection = { date: string; from: string; to: string };

function slotLabel(slot: WeekSlot, zone: string): { time: string; text: string } {
  const time = `${toCampus(slot.start, zone).time}–${toCampus(slot.end, zone).time}`;
  if (slot.mine) {
    return { time, text: `${slot.title ?? "Your booking"} (you)` };
  }
  if (slot.title) {
    return { time, text: slot.bookedBy ? `${slot.title} · ${slot.bookedBy}` : slot.title };
  }
  return { time, text: "Booked" };
}

/**
 * Monday to Sunday of one room in campus time. Bookings are drawn by their campus start and end,
 * so a week with a daylight-saving switch still shows 07:00 where people expect it. Free hours in
 * the future are buttons that preselect that hour in the booking form.
 */
export function WeekView({
  view,
  now = new Date(),
  onSelect,
}: {
  view: WeekViewData;
  now?: Date;
  /** Leave out to show the week read-only (e.g. a room the user may not book). */
  onSelect?: (selection: SlotSelection) => void;
}) {
  const config = useCampusConfig();
  const zone = config.timeZone;
  const opens = timeToMinutes(config.opensAt);
  const closes = timeToMinutes(config.closesAt);
  const hours = Array.from({ length: Math.ceil((closes - opens) / 60) }, (_, i) => opens + i * 60);
  const days = Array.from({ length: 7 }, (_, i) => addDays(view.weekStart, i));
  const nowIso = now.toISOString();

  return (
    <div className="overflow-x-auto">
      <div className="grid min-w-[720px] grid-cols-[3.5rem_repeat(7,minmax(0,1fr))] text-sm">
        <div />
        {days.map((day) => (
          <div key={day} className="border-b border-zinc-200 px-1 pb-1 text-center font-medium dark:border-zinc-800">
            {formatDay(day)}
          </div>
        ))}

        <div className="relative" style={{ height: hours.length * HOUR_PX }} aria-hidden>
          {hours.map((h, i) => (
            <div key={h} className="absolute right-2 -translate-y-1/2 text-xs text-zinc-500" style={{ top: i * HOUR_PX }}>
              {minutesToTime(h)}
            </div>
          ))}
        </div>

        {days.map((day) => {
          const bookings = view.bookings.filter((b) => toCampus(b.start, zone).date === day);
          return (
            <section
              key={day}
              aria-label={formatDay(day)}
              className="relative border-l border-zinc-200 dark:border-zinc-800"
              style={{ height: hours.length * HOUR_PX }}
            >
              {hours.map((h, i) => {
                const from = minutesToTime(h);
                const to = minutesToTime(Math.min(h + 60, closes));
                const past = campusToUtc(day, from, zone) < nowIso;
                const taken = bookings.some((b) => {
                  const s = toCampus(b.start, zone).minutes;
                  const e = toCampus(b.end, zone).minutes;
                  return s < h + 60 && e > h;
                });
                const selectable = onSelect && !past && !taken;
                return (
                  <div key={h} className="absolute inset-x-0 border-t border-zinc-100 dark:border-zinc-900" style={{ top: i * HOUR_PX, height: HOUR_PX }}>
                    {selectable ? (
                      <button
                        type="button"
                        className="h-full w-full hover:bg-sky-50 focus-visible:bg-sky-50 dark:hover:bg-sky-950 dark:focus-visible:bg-sky-950"
                        aria-label={`Book ${formatDay(day)}, ${from}–${to}`}
                        onClick={() => onSelect({ date: day, from, to })}
                      />
                    ) : (
                      past && <div className="h-full w-full bg-zinc-50 dark:bg-zinc-900/50" />
                    )}
                  </div>
                );
              })}

              {bookings.map((slot) => {
                const top = ((toCampus(slot.start, zone).minutes - opens) / 60) * HOUR_PX;
                const height = ((toCampus(slot.end, zone).minutes - toCampus(slot.start, zone).minutes) / 60) * HOUR_PX;
                const label = slotLabel(slot, zone);
                return (
                  <div
                    key={`${slot.start}-${slot.end}`}
                    data-mine={slot.mine || undefined}
                    className="absolute inset-x-0.5 overflow-hidden rounded border px-1 py-0.5 text-xs border-zinc-300 bg-zinc-200 text-zinc-800 data-mine:border-sky-400 data-mine:bg-sky-100 data-mine:text-sky-950 dark:border-zinc-600 dark:bg-zinc-700 dark:text-zinc-100 dark:data-mine:bg-sky-900 dark:data-mine:text-sky-50"
                    style={{ top, height: Math.max(height, 16) }}
                  >
                    <span className="font-medium">{label.time}</span> <span>{label.text}</span>
                  </div>
                );
              })}
            </section>
          );
        })}
      </div>
    </div>
  );
}
