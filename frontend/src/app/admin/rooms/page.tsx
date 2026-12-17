import type { Metadata } from "next";
import { RoomAdmin } from "@/components/admin/room-admin";
import { RequireAuth } from "@/components/require-auth";

export const metadata: Metadata = { title: "Manage rooms · Raumplaner" };

export default function ManageRoomsPage() {
  return (
    <main className="mx-auto flex w-full max-w-5xl flex-col gap-6 px-6 py-10">
      <h1 className="text-2xl font-semibold tracking-tight">Manage rooms</h1>
      <RequireAuth roles={["ADMIN"]}>
        <RoomAdmin />
      </RequireAuth>
    </main>
  );
}
