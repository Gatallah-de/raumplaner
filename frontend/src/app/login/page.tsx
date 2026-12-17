import { Suspense } from "react";
import type { Metadata } from "next";
import { LoginFormFromUrl } from "@/components/auth/login-form";

export const metadata: Metadata = { title: "Log in · Raumplaner" };

export default function LoginPage() {
  return (
    <main className="mx-auto w-full max-w-sm px-6 py-16">
      <h1 className="mb-6 text-2xl font-semibold tracking-tight">Log in</h1>
      {/* The form reads ?next= from the URL, which needs a Suspense boundary so the rest of the
          page can be prerendered. */}
      <Suspense>
        <LoginFormFromUrl />
      </Suspense>
    </main>
  );
}
