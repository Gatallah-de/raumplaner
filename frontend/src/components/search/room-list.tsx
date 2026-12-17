import Link from "next/link";
import type { Role } from "@/lib/auth";
import type { Room, RoomFilters } from "@/lib/rooms";
import { ROOM_TYPE_LABELS } from "@/lib/rooms";
import { formatDay } from "@/lib/time";

/** Students may only book seminar rooms (backend rule ROOM_TYPE_NOT_ALLOWED); say so up front. */
export function canBook(role: Role, room: Room): boolean {
  return role !== "STUDENT" || room.type === "SEMINAR";
}

/** Link to the room's week, carrying the searched time so the booking form is prefilled. */
function roomHref(room: Room, filters: RoomFilters): string {
  const params = new URLSearchParams();
  if (filters.date) {
    params.set("date", filters.date);
    if (filters.from && filters.to) {
      params.set("from", filters.from);
      params.set("to", filters.to);
    }
  }
  const query = params.toString();
  return `/rooms/${room.id}${query ? `?${query}` : ""}`;
}

export function RoomList({ rooms, filters, role }: { rooms: Room[]; filters: RoomFilters; role: Role }) {
  const window = filters.date && filters.from && filters.to ? `${formatDay(filters.date)}, ${filters.from}–${filters.to}` : null;

  if (rooms.length === 0) {
    return (
      <p className="rounded border border-dashed border-zinc-300 p-6 text-center text-zinc-600 dark:border-zinc-700 dark:text-zinc-400">
        No room matches these filters{window ? ` for ${window}` : ""}. Try another time or fewer filters.
      </p>
    );
  }

  return (
    <section aria-label="Rooms">
      <p className="mb-3 text-sm text-zinc-600 dark:text-zinc-400" role="status">
        {rooms.length} {rooms.length === 1 ? "room" : "rooms"}
        {window ? ` free on ${window}` : ""}
      </p>
      <ul className="grid gap-3 sm:grid-cols-2">
        {rooms.map((room) => {
          const bookable = canBook(role, room);
          const linkText = bookable ? (window ? "Book this room" : "Week & booking") : "View week";
          return (
            <li key={room.id} className="flex flex-col gap-2 rounded border border-zinc-200 p-4 dark:border-zinc-800">
              <div className="flex items-baseline justify-between gap-2">
                <h2 className="font-semibold">{room.name}</h2>
                <span className="text-sm text-zinc-500">{ROOM_TYPE_LABELS[room.type]}</span>
              </div>
              <p className="text-sm text-zinc-600 dark:text-zinc-400">
                {room.building} · up to {room.capacity} people
              </p>
              {room.equipment.length > 0 && (
                <p className="text-sm text-zinc-600 dark:text-zinc-400">
                  {room.equipment.map((e) => (e.quantity > 1 ? `${e.quantity}× ${e.name}` : e.name)).join(", ")}
                </p>
              )}
              <div className="mt-auto flex items-center gap-3 pt-1 text-sm">
                {/* The label repeats the room name so screen-reader link lists are not "Book this room" x 10. */}
                <Link href={roomHref(room, filters)} aria-label={`${linkText} ${room.name}`} className="font-medium underline">
                  {linkText}
                </Link>
                {!bookable && <span className="text-amber-700 dark:text-amber-400">Students can book seminar rooms only</span>}
              </div>
            </li>
          );
        })}
      </ul>
    </section>
  );
}
