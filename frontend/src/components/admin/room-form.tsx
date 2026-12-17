"use client";

import { useState } from "react";
import type { FormEvent } from "react";
import { FormError, SelectField, SubmitButton, TextField, fieldError } from "@/components/form";
import { ApiError } from "@/lib/api";
import type { Equipment, Room, RoomRequest, RoomType } from "@/lib/rooms";
import { ROOM_TYPE_LABELS, createRoom, updateRoom } from "@/lib/rooms";

/** Create (no `room`) or edit a room. Saving replaces all fields, including the equipment list. */
export function RoomForm({
  room,
  equipment,
  onSaved,
  onCancel,
}: {
  room?: Room;
  equipment: Equipment[];
  onSaved: (room: Room) => void;
  onCancel: () => void;
}) {
  const [name, setName] = useState(room?.name ?? "");
  const [building, setBuilding] = useState(room?.building ?? "");
  const [capacity, setCapacity] = useState(room ? String(room.capacity) : "");
  const [type, setType] = useState<RoomType>(room?.type ?? "SEMINAR");
  /** Selected equipment: code -> quantity as typed. */
  const [items, setItems] = useState<Record<string, string>>(
    Object.fromEntries((room?.equipment ?? []).map((e) => [e.code, String(e.quantity)])),
  );
  const [error, setError] = useState<unknown>(null);
  const [pending, setPending] = useState(false);

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const body: RoomRequest = {
      name,
      building,
      capacity: Number(capacity),
      type,
      equipment: Object.entries(items).map(([code, quantity]) => ({ code, quantity: Number(quantity) || 1 })),
    };
    setPending(true);
    setError(null);
    try {
      onSaved(room ? await updateRoom(room.id, body) : await createRoom(body));
    } catch (e) {
      setError(e);
      setPending(false);
    }
  }

  function toggle(code: string) {
    setItems((current) => {
      const next = { ...current };
      if (code in next) {
        delete next[code];
      } else {
        next[code] = "1";
      }
      return next;
    });
  }

  // A taken name is a 409, not a validation error; it still belongs at the name field.
  const nameTaken = error instanceof ApiError && error.code === "ROOM_NAME_TAKEN" ? error.message : undefined;
  const equipmentErrors = error instanceof ApiError ? error.fieldErrors.filter((e) => e.field.startsWith("equipment")) : [];

  return (
    <form onSubmit={handleSubmit} aria-label={room ? `Edit ${room.name}` : "New room"} className="flex flex-col gap-4 rounded border border-zinc-200 p-4 dark:border-zinc-800">
      <h2 className="font-semibold">{room ? `Edit ${room.name}` : "New room"}</h2>
      {!nameTaken && <FormError error={error} />}
      <div className="grid gap-3 sm:grid-cols-2">
        <TextField label="Name" required maxLength={100} value={name} onChange={(e) => setName(e.target.value)} error={nameTaken ?? fieldError(error, "name")} />
        <TextField label="Building" required maxLength={100} value={building} onChange={(e) => setBuilding(e.target.value)} error={fieldError(error, "building")} />
        <TextField
          label="Capacity"
          type="number"
          required
          min={1}
          max={2000}
          value={capacity}
          onChange={(e) => setCapacity(e.target.value)}
          error={fieldError(error, "capacity")}
        />
        <SelectField label="Type" value={type} onChange={(e) => setType(e.target.value as RoomType)} error={fieldError(error, "type")}>
          {(Object.keys(ROOM_TYPE_LABELS) as RoomType[]).map((t) => (
            <option key={t} value={t}>
              {ROOM_TYPE_LABELS[t]}
            </option>
          ))}
        </SelectField>
      </div>

      <fieldset className="flex flex-col gap-2">
        <legend className="mb-1 text-sm font-medium">Equipment</legend>
        <div className="grid gap-2 sm:grid-cols-2">
          {equipment.map((item) => {
            const selected = item.code in items;
            return (
              <div key={item.code} className="flex items-center gap-2 text-sm">
                <label className="flex flex-1 items-center gap-1.5">
                  <input type="checkbox" checked={selected} onChange={() => toggle(item.code)} />
                  {item.name}
                </label>
                {selected && (
                  <input
                    type="number"
                    min={1}
                    max={1000}
                    aria-label={`${item.name} quantity`}
                    className="w-20 rounded border border-zinc-300 bg-white px-2 py-1 dark:border-zinc-700 dark:bg-zinc-900"
                    value={items[item.code]}
                    onChange={(e) => setItems((current) => ({ ...current, [item.code]: e.target.value }))}
                  />
                )}
              </div>
            );
          })}
        </div>
        {equipmentErrors.map((e) => (
          <p key={e.field + e.message} className="text-sm text-red-700 dark:text-red-400">
            {e.message}
          </p>
        ))}
      </fieldset>

      <div className="flex gap-3">
        <SubmitButton pending={pending}>{room ? "Save changes" : "Create room"}</SubmitButton>
        <button type="button" className="underline" onClick={onCancel}>
          Cancel
        </button>
      </div>
    </form>
  );
}
