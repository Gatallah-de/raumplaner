import { api } from "./api";

export type RoomType = "LECTURE" | "SEMINAR" | "LAB";

export const ROOM_TYPE_LABELS: Record<RoomType, string> = {
  LECTURE: "Lecture hall",
  SEMINAR: "Seminar room",
  LAB: "Lab",
};

export type Equipment = { code: string; name: string };

export type Room = {
  id: number;
  name: string;
  building: string;
  capacity: number;
  type: RoomType;
  active: boolean;
  equipment: { code: string; name: string; quantity: number }[];
};

export type WeekSlot = {
  id: number | null;
  start: string;
  end: string;
  mine: boolean;
  /** Only for the viewer's own bookings and for admins. */
  title: string | null;
  bookedBy: string | null;
};

export type WeekView = {
  room: Room;
  weekStart: string;
  weekEnd: string;
  timeZone: string;
  /** "07:00:00" */
  opensAt: string;
  closesAt: string;
  bookings: WeekSlot[];
};

/** Filters of the room search, as kept in the URL. Empty strings mean "not set". */
export type RoomFilters = {
  date: string;
  from: string;
  to: string;
  minCapacity: string;
  type: RoomType | "";
  equipment: string[];
};

export const EMPTY_FILTERS: RoomFilters = { date: "", from: "", to: "", minCapacity: "", type: "", equipment: [] };

export function filtersFromParams(params: URLSearchParams): RoomFilters {
  const type = params.get("type");
  return {
    date: params.get("date") ?? "",
    from: params.get("from") ?? "",
    to: params.get("to") ?? "",
    minCapacity: params.get("minCapacity") ?? "",
    type: type === "LECTURE" || type === "SEMINAR" || type === "LAB" ? type : "",
    equipment: (params.get("equipment") ?? "").split(",").filter(Boolean),
  };
}

/** Only the filters that are set, in a stable order (used for both the URL and the API call). */
export function filtersToParams(filters: RoomFilters): URLSearchParams {
  const params = new URLSearchParams();
  for (const key of ["date", "from", "to", "minCapacity", "type"] as const) {
    if (filters[key]) {
      params.set(key, filters[key]);
    }
  }
  if (filters.equipment.length > 0) {
    params.set("equipment", filters.equipment.join(","));
  }
  return params;
}

export function searchRooms(params: URLSearchParams, signal?: AbortSignal): Promise<Room[]> {
  const query = params.toString();
  return api<Room[]>(query ? `/api/rooms?${query}` : "/api/rooms", { signal });
}

export function fetchEquipment(signal?: AbortSignal): Promise<Equipment[]> {
  return api<Equipment[]>("/api/equipment", { signal });
}

export function fetchWeek(roomId: number, start: string | null, signal?: AbortSignal): Promise<WeekView> {
  return api<WeekView>(`/api/rooms/${roomId}/week${start ? `?start=${start}` : ""}`, { signal });
}
