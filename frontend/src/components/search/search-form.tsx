"use client";

import { useState } from "react";
import type { FormEvent } from "react";
import { SelectField, TextField, fieldError } from "@/components/form";
import type { Equipment, RoomFilters, RoomType } from "@/lib/rooms";
import { EMPTY_FILTERS, ROOM_TYPE_LABELS } from "@/lib/rooms";
import { useCampusConfig } from "@/components/config-provider";
import { timeSteps } from "@/lib/time";

/**
 * The search filters. Date and times are campus time; leaving them empty lists rooms regardless
 * of bookings. Server-side validation errors (e.g. "to must be after from") show at their field.
 */
export function SearchForm({
  initial,
  equipment,
  error,
  onSearch,
}: {
  initial: RoomFilters;
  equipment: Equipment[];
  error: unknown;
  onSearch: (filters: RoomFilters) => void;
}) {
  const config = useCampusConfig();
  const TIMES = timeSteps(config.opensAt, config.closesAt, config.slotMinutes);
  const [filters, setFilters] = useState(initial);
  const set = <K extends keyof RoomFilters>(key: K, value: RoomFilters[K]) => setFilters((f) => ({ ...f, [key]: value }));

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    onSearch(filters);
  }

  function toggleEquipment(code: string) {
    set("equipment", filters.equipment.includes(code) ? filters.equipment.filter((c) => c !== code) : [...filters.equipment, code]);
  }

  return (
    <form role="search" aria-label="Find a room" onSubmit={handleSubmit} className="flex flex-col gap-4 rounded border border-zinc-200 p-4 dark:border-zinc-800">
      <div className="grid grid-cols-2 gap-3 sm:grid-cols-5">
        <TextField label="Date" type="date" value={filters.date} onChange={(e) => set("date", e.target.value)} error={fieldError(error, "date")} />
        <SelectField label="From" value={filters.from} onChange={(e) => set("from", e.target.value)} error={fieldError(error, "from")}>
          <option value="">Any time</option>
          {TIMES.slice(0, -1).map((t) => (
            <option key={t}>{t}</option>
          ))}
        </SelectField>
        <SelectField label="To" value={filters.to} onChange={(e) => set("to", e.target.value)} error={fieldError(error, "to")}>
          <option value="">Any time</option>
          {TIMES.slice(1).map((t) => (
            <option key={t}>{t}</option>
          ))}
        </SelectField>
        <TextField
          label="People"
          type="number"
          min={1}
          max={2000}
          inputMode="numeric"
          value={filters.minCapacity}
          onChange={(e) => set("minCapacity", e.target.value)}
          error={fieldError(error, "minCapacity")}
        />
        <SelectField label="Room type" value={filters.type} onChange={(e) => set("type", e.target.value as RoomType | "")} error={fieldError(error, "type")}>
          <option value="">Any type</option>
          {(Object.keys(ROOM_TYPE_LABELS) as RoomType[]).map((type) => (
            <option key={type} value={type}>
              {ROOM_TYPE_LABELS[type]}
            </option>
          ))}
        </SelectField>
      </div>

      {equipment.length > 0 && (
        <fieldset className="flex flex-wrap gap-x-4 gap-y-2 text-sm">
          <legend className="mb-1 font-medium">Equipment (all of)</legend>
          {equipment.map((item) => (
            <label key={item.code} className="flex items-center gap-1.5">
              <input type="checkbox" checked={filters.equipment.includes(item.code)} onChange={() => toggleEquipment(item.code)} />
              {item.name}
            </label>
          ))}
          {fieldError(error, "equipment") && <span className="text-red-700 dark:text-red-400">{fieldError(error, "equipment")}</span>}
        </fieldset>
      )}

      <div className="flex gap-3">
        <button type="submit" className="rounded bg-zinc-900 px-4 py-2 font-medium text-white hover:bg-zinc-700 dark:bg-white dark:text-zinc-900">
          Search
        </button>
        <button
          type="button"
          className="text-sm text-zinc-600 underline dark:text-zinc-400"
          onClick={() => {
            setFilters(EMPTY_FILTERS);
            onSearch(EMPTY_FILTERS);
          }}
        >
          Clear filters
        </button>
      </div>
    </form>
  );
}
