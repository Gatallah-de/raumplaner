import { Suspense } from "react";
import type { Metadata } from "next";
import { MyBookings } from "@/components/bookings/my-bookings";
import { RequireAuth } from "@/components/require-auth";

export const metadata: Metadata = { title: "My bookings · Raumplaner" };

export default function MyBookingsPage() {
  return (
    <main className="mx-auto flex w-full max-w-3xl flex-col gap-6 px-6 py-10">
      <h1 className="text-2xl font-semibold tracking-tight">My bookings</h1>
      <RequireAuth>
        {/* The list reads ?scope= from the URL, which needs a Suspense boundary. */}
        <Suspense>
          <MyBookings />
        </Suspense>
      </RequireAuth>
    </main>
  );
}
