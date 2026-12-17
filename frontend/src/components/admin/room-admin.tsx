"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { ConfirmButton } from "@/components/bookings/confirm-button";
import { FormError } from "@/components/form";
import { RoomForm } from "./room-form";
import { ApiError } from "@/lib/api";
import type { Equipment, Room } from "@/lib/rooms";
import { ROOM_TYPE_LABELS, deactivateRoom, fetchAllRooms, fetchEquipment, reactivateRoom } from "@/lib/rooms";

type Editing = { mode: "new" } | { mode: "edit"; room: Room } | null;
type Problem = { error: unknown; room?: Room };

/** Admin room management: all rooms (inactive ones too), create, edit, deactivate, reactivate. */
export function RoomAdmin() {
  const [rooms, setRooms] = useState<Room[] | null>(null);
  const [equipment, setEquipment] = useState<Equipment[]>([]);
  const [reloads, setReloads] = useState(0);
  const [editing, setEditing] = useState<Editing>(null);
  const [message, setMessage] = useState<string | null>(null);
  const [problem, setProblem] = useState<Problem | null>(null);

  useEffect(() => {
    const controller = new AbortController();
    fetchEquipment(controller.signal)
      .then(setEquipment)
      .catch(() => undefined);
    return () => controller.abort();
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    fetchAllRooms(controller.signal)
      .then(setRooms)
      .catch((error: unknown) => {
        if (!controller.signal.aborted) {
          setProblem({ error });
        }
      });
    return () => controller.abort();
  }, [reloads]);

  function done(text: string) {
    setEditing(null);
    setProblem(null);
    setMessage(text);
    setReloads((n) => n + 1);
  }

  async function deactivate(room: Room) {
    await deactivateRoom(room.id);
    done(`${room.name} is deactivated. Nobody can book it until it is reactivated.`);
  }

  async function reactivate(room: Room) {
    setMessage(null);
    try {
      await reactivateRoom(room.id);
      done(`${room.name} is active again.`);
    } catch (error) {
      setProblem({ error, room });
    }
  }

  const futureBookings = problem?.error instanceof ApiError && problem.error.code === "ROOM_HAS_FUTURE_BOOKINGS";

  return (
    <div className="flex flex-col gap-6">
      {message && (
        <p role="status" className="rounded border border-green-300 bg-green-50 px-3 py-2 text-sm text-green-900 dark:border-green-800 dark:bg-green-950 dark:text-green-100">
          {message}
        </p>
      )}
      {problem && (
        <div className="flex flex-col gap-1">
          <FormError error={problem.error} />
          {futureBookings && problem.room && (
            <Link href={`/rooms/${problem.room.id}`} className="text-sm underline">
              Open {problem.room.name} to see and cancel its bookings
            </Link>
          )}
        </div>
      )}

      {editing ? (
        <RoomForm
          key={editing.mode === "edit" ? editing.room.id : "new"}
          room={editing.mode === "edit" ? editing.room : undefined}
          equipment={equipment}
          onSaved={(room) => done(editing.mode === "edit" ? `Saved ${room.name}.` : `Created ${room.name}.`)}
          onCancel={() => setEditing(null)}
        />
      ) : (
        <button
          type="button"
          className="self-start rounded bg-zinc-900 px-4 py-2 font-medium text-white hover:bg-zinc-700 dark:bg-white dark:text-zinc-900"
          onClick={() => {
            setMessage(null);
            setProblem(null);
            setEditing({ mode: "new" });
          }}
        >
          Add room
        </button>
      )}

      {!rooms && !problem && (
        <p role="status" className="text-zinc-500">
          Loading…
        </p>
      )}
      {rooms && rooms.length === 0 && <p className="text-zinc-600 dark:text-zinc-400">No rooms yet. Add the first one.</p>}
      {rooms && rooms.length > 0 && (
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <caption className="sr-only">All rooms</caption>
            <thead className="border-b border-zinc-200 text-zinc-600 dark:border-zinc-800 dark:text-zinc-400">
              <tr>
                <th scope="col" className="py-2 pr-4 font-medium">Room</th>
                <th scope="col" className="py-2 pr-4 font-medium">Type</th>
                <th scope="col" className="py-2 pr-4 font-medium">Capacity</th>
                <th scope="col" className="py-2 pr-4 font-medium">Equipment</th>
                <th scope="col" className="py-2 pr-4 font-medium">Status</th>
                <th scope="col" className="py-2 font-medium"><span className="sr-only">Actions</span></th>
              </tr>
            </thead>
            <tbody>
              {rooms.map((room) => (
                <tr key={room.id} aria-label={room.name} className="border-b border-zinc-100 align-top data-inactive:text-zinc-500 dark:border-zinc-900" data-inactive={!room.active || undefined}>
                  <th scope="row" className="py-2 pr-4 font-medium">
                    <Link href={`/rooms/${room.id}`} className="underline">
                      {room.name}
                    </Link>
                    <div className="font-normal text-zinc-500">{room.building}</div>
                  </th>
                  <td className="py-2 pr-4">{ROOM_TYPE_LABELS[room.type]}</td>
                  <td className="py-2 pr-4">{room.capacity}</td>
                  <td className="py-2 pr-4">{room.equipment.map((e) => (e.quantity > 1 ? `${e.quantity}× ${e.name}` : e.name)).join(", ") || "–"}</td>
                  <td className="py-2 pr-4">{room.active ? "Active" : "Deactivated"}</td>
                  <td className="py-2">
                    <div className="flex flex-col items-start gap-1">
                      <button
                        type="button"
                        className="text-sm underline"
                        aria-label={`Edit ${room.name}`}
                        onClick={() => {
                          setMessage(null);
                          setProblem(null);
                          setEditing({ mode: "edit", room });
                        }}
                      >
                        Edit
                      </button>
                      {room.active ? (
                        <ConfirmButton
                          label="Deactivate"
                          question={`Deactivate ${room.name}?`}
                          confirmLabel="Yes, deactivate"
                          onConfirm={() => {
                            setMessage(null);
                            setProblem(null);
                            return deactivate(room);
                          }}
                          onError={(error) => setProblem({ error, room })}
                        />
                      ) : (
                        <button type="button" className="text-sm underline" onClick={() => reactivate(room)}>
                          Reactivate
                        </button>
                      )}
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
