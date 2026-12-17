import { Suspense } from "react";
import { notFound } from "next/navigation";
import { RequireAuth } from "@/components/require-auth";
import { RoomPage } from "@/components/rooms/room-page";

export default function Page({ params }: PageProps<"/rooms/[id]">) {
  return (
    <main className="mx-auto w-full max-w-6xl px-6 py-10">
      <RequireAuth>
        {/* The room id and ?week= are only known at request time, so they load behind Suspense. */}
        <Suspense fallback={<p className="text-zinc-500">Loading…</p>}>
          <RoomFromParams params={params} />
        </Suspense>
      </RequireAuth>
    </main>
  );
}

async function RoomFromParams({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  if (!/^\d+$/.test(id)) {
    notFound();
  }
  return <RoomPage roomId={Number(id)} />;
}
