import { api } from "./api";

/** Booking settings from the backend (GET /api/config); the frontend keeps no copy of its own. */
export type CampusConfig = {
  /** IANA zone, e.g. "Europe/Berlin". All dates and times in the UI are in this zone. */
  timeZone: string;
  /** "07:00:00" */
  opensAt: string;
  closesAt: string;
  slotMinutes: number;
  maxDurationMinutes: number;
  weeklyLimits: { student: number; staff: number };
};

export function fetchConfig(signal?: AbortSignal): Promise<CampusConfig> {
  return api<CampusConfig>("/api/config", { signal });
}
