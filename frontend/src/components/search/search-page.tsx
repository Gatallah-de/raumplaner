"use client";

import { useEffect, useState } from "react";
import { usePathname, useRouter, useSearchParams } from "next/navigation";
import { useAuth } from "@/components/auth-provider";
import { useCampusConfig } from "@/components/config-provider";
import { FormError } from "@/components/form";
import { RoomList } from "./room-list";
import { SearchForm } from "./search-form";
import type { Equipment, Room, RoomFilters } from "@/lib/rooms";
import { fetchEquipment, filtersFromParams, filtersToParams, searchRooms } from "@/lib/rooms";

type Result = { query: string; rooms: Room[] | null; error: unknown };

/**
 * Room search. The filters live in the URL (?date=...&from=...), so a search can be shared or
 * bookmarked and survives a reload; the results always follow the URL.
 */
export function SearchPage() {
  const auth = useAuth();
  const config = useCampusConfig();
  const router = useRouter();
  const pathname = usePathname();
  const query = filtersToParams(filtersFromParams(useSearchParams())).toString();
  const filters = filtersFromParams(new URLSearchParams(query));

  const [equipment, setEquipment] = useState<Equipment[]>([]);
  const [result, setResult] = useState<Result | null>(null);

  useEffect(() => {
    const controller = new AbortController();
    fetchEquipment(controller.signal)
      .then(setEquipment)
      .catch(() => undefined); // The checkboxes are optional; the search works without them.
    return () => controller.abort();
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    searchRooms(new URLSearchParams(query), controller.signal)
      .then((rooms) => setResult({ query, rooms, error: null }))
      .catch((error: unknown) => {
        if (!controller.signal.aborted) {
          setResult({ query, rooms: null, error });
        }
      });
    return () => controller.abort();
  }, [query]);

  function handleSearch(next: RoomFilters) {
    const nextQuery = filtersToParams(next).toString();
    router.replace(nextQuery ? `${pathname}?${nextQuery}` : pathname);
  }

  const current = result?.query === query ? result : null;
  const role = auth.status === "authenticated" ? auth.user.role : "STUDENT";

  return (
    <div className="flex flex-col gap-6">
      {/* key: when the URL changes from outside (back button), the form shows the new filters. */}
      <SearchForm key={query} initial={filters} equipment={equipment} error={current?.error} onSearch={handleSearch} />
      {role === "STUDENT" && (
        <p className="text-sm text-zinc-600 dark:text-zinc-400">
          As a student you can book seminar rooms, up to {config.weeklyLimits.student} bookings per week.
        </p>
      )}
      {!current && (
        <p role="status" className="text-zinc-500">
          Searching…
        </p>
      )}
      {current?.error != null && <FormError error={current.error} />}
      {current?.rooms && <RoomList rooms={current.rooms} filters={filters} role={role} />}
    </div>
  );
}
