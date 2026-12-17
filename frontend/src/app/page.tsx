"use client";

import Link from "next/link";
import { useAuth } from "@/components/auth-provider";

export default function Home() {
  const auth = useAuth();
  return (
    <main className="mx-auto flex w-full max-w-5xl flex-1 flex-col gap-4 px-6 py-16">
      <h1 className="text-3xl font-semibold tracking-tight">Raumplaner</h1>
      <p className="text-lg text-zinc-600 dark:text-zinc-400">Find a free room, book it, and see the week at a glance.</p>
      {auth.status === "anonymous" && (
        <p>
          <Link href="/login" className="underline">
            Log in
          </Link>{" "}
          or{" "}
          <Link href="/register" className="underline">
            create an account
          </Link>{" "}
          to book rooms.
        </p>
      )}
      {auth.status === "authenticated" && (
        <p>Welcome, {auth.user.displayName}. Room search comes in the next milestone.</p>
      )}
    </main>
  );
}
