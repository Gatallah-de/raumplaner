import { Suspense } from "react";
import { RequireAuth } from "@/components/require-auth";
import { SearchPage } from "@/components/search/search-page";

export default function Home() {
  return (
    <main className="mx-auto flex w-full max-w-5xl flex-1 flex-col gap-6 px-6 py-10">
      <h1 className="text-2xl font-semibold tracking-tight">Find a room</h1>
      <RequireAuth>
        {/* The search reads its filters from the URL, which needs a Suspense boundary. */}
        <Suspense>
          <SearchPage />
        </Suspense>
      </RequireAuth>
    </main>
  );
}
