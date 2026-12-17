import { RequireAuth } from "@/components/require-auth";

export default function ManageRoomsPage() {
  return (
    <main className="mx-auto w-full max-w-5xl px-6 py-16">
      <RequireAuth roles={["ADMIN"]}>
        <h1 className="text-2xl font-semibold tracking-tight">Manage rooms</h1>
        <p className="text-zinc-600 dark:text-zinc-400">Coming in milestone M7.</p>
      </RequireAuth>
    </main>
  );
}
