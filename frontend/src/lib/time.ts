/**
 * Campus time helpers. The backend stores UTC instants; people think in campus time
 * (Europe/Berlin), whatever time zone their browser is in. Dates are "YYYY-MM-DD" strings and
 * times "HH:mm" strings in campus time, so a date never shifts by a day because of the browser.
 */

/** Must match the backend's raumplaner.campus-zone. The week view also reports it. */
export const CAMPUS_TIME_ZONE = "Europe/Berlin";

const partsFormatters = new Map<string, Intl.DateTimeFormat>();

function partsIn(instant: Date, zone: string) {
  let formatter = partsFormatters.get(zone);
  if (!formatter) {
    formatter = new Intl.DateTimeFormat("en-US", {
      timeZone: zone,
      hourCycle: "h23",
      year: "numeric",
      month: "2-digit",
      day: "2-digit",
      hour: "2-digit",
      minute: "2-digit",
      second: "2-digit",
    });
    partsFormatters.set(zone, formatter);
  }
  const parts = formatter.formatToParts(instant);
  const get = (type: Intl.DateTimeFormatPartTypes) => Number(parts.find((p) => p.type === type)?.value);
  return { year: get("year"), month: get("month"), day: get("day"), hour: get("hour"), minute: get("minute"), second: get("second") };
}

const pad = (n: number) => String(n).padStart(2, "0");

/** Minutes the zone is ahead of UTC at that instant (60 for CET, 120 for CEST). */
function offsetMinutes(utcMs: number, zone: string): number {
  const p = partsIn(new Date(utcMs), zone);
  return (Date.UTC(p.year, p.month - 1, p.day, p.hour, p.minute, p.second) - utcMs) / 60_000;
}

/** Campus date + time to a UTC ISO string, e.g. ("2027-03-28", "10:00") -> "2027-03-28T08:00:00.000Z". */
export function campusToUtc(date: string, time: string, zone = CAMPUS_TIME_ZONE): string {
  const [y, m, d] = date.split("-").map(Number);
  const [h, min] = time.split(":").map(Number);
  const naive = Date.UTC(y, m - 1, d, h, min);
  // Two passes: the offset can differ between the naive guess and the real instant near a DST switch.
  let utc = naive - offsetMinutes(naive, zone) * 60_000;
  utc = naive - offsetMinutes(utc, zone) * 60_000;
  return new Date(utc).toISOString();
}

/** A UTC instant as campus date, time and minutes since midnight. */
export function toCampus(iso: string, zone = CAMPUS_TIME_ZONE): { date: string; time: string; minutes: number } {
  const p = partsIn(new Date(iso), zone);
  return {
    date: `${p.year}-${pad(p.month)}-${pad(p.day)}`,
    time: `${pad(p.hour)}:${pad(p.minute)}`,
    minutes: p.hour * 60 + p.minute,
  };
}

export function todayOnCampus(now = new Date(), zone = CAMPUS_TIME_ZONE): string {
  return toCampus(now.toISOString(), zone).date;
}

/** Calendar arithmetic on "YYYY-MM-DD" strings (no time zone involved). */
export function addDays(date: string, days: number): string {
  const [y, m, d] = date.split("-").map(Number);
  return new Date(Date.UTC(y, m - 1, d + days)).toISOString().slice(0, 10);
}

const dayLabel = new Intl.DateTimeFormat("en-GB", { weekday: "short", day: "numeric", month: "short", timeZone: "UTC" });
const longDayLabel = new Intl.DateTimeFormat("en-GB", { weekday: "long", day: "numeric", month: "long", year: "numeric", timeZone: "UTC" });

/** "Tue 2 Mar" for "2027-03-02". */
export function formatDay(date: string): string {
  const [y, m, d] = date.split("-").map(Number);
  return dayLabel.format(new Date(Date.UTC(y, m - 1, d)));
}

/** "Tuesday 2 March 2027" for "2027-03-02". */
export function formatLongDay(date: string): string {
  const [y, m, d] = date.split("-").map(Number);
  return longDayLabel.format(new Date(Date.UTC(y, m - 1, d)));
}

/** "HH:mm" (or "HH:mm:ss" from the backend) to minutes since midnight. */
export function timeToMinutes(time: string): number {
  const [h, m] = time.split(":").map(Number);
  return h * 60 + m;
}

export function minutesToTime(minutes: number): string {
  return `${pad(Math.floor(minutes / 60))}:${pad(minutes % 60)}`;
}

/** Times on the booking grid between opening and closing, e.g. 07:00, 07:15, ... 22:00. */
export function timeSteps(opensAt = "07:00", closesAt = "22:00", stepMinutes = 15): string[] {
  const steps: string[] = [];
  for (let t = timeToMinutes(opensAt); t <= timeToMinutes(closesAt); t += stepMinutes) {
    steps.push(minutesToTime(t));
  }
  return steps;
}
