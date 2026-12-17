"use client";

import { Suspense } from "react";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useAuth } from "./auth-provider";
import { ROLE_LABELS } from "@/lib/auth";
import type { Role } from "@/lib/auth";

type NavItem = { href: string; label: string; roles?: Role[] };

/** Links shown when logged in; `roles` limits a link to those roles. */
export const NAV_ITEMS: NavItem[] = [
  { href: "/", label: "Find a room" },
  { href: "/bookings", label: "My bookings" },
  { href: "/admin/rooms", label: "Manage rooms", roles: ["ADMIN"] },
];

export function NavBar() {
  const auth = useAuth();
  const router = useRouter();

  async function handleLogout() {
    await auth.logout().catch(() => undefined);
    router.push("/login");
  }

  return (
    <header className="border-b border-zinc-200 bg-white dark:border-zinc-800 dark:bg-zinc-950">
      <nav aria-label="Main" className="mx-auto flex max-w-5xl flex-wrap items-center gap-x-6 gap-y-2 px-6 py-3">
        <Link href="/" className="text-lg font-semibold tracking-tight">
          Raumplaner
        </Link>

        {auth.status === "authenticated" && (
          <>
            <ul className="flex flex-1 flex-wrap gap-4 text-sm">
              {NAV_ITEMS.filter((item) => !item.roles || item.roles.includes(auth.user.role)).map((item) => (
                <li key={item.href}>
                  {/* The current path is request data on dynamic routes (/rooms/[id]), so only the
                      "current page" mark waits for it; the link itself is part of the static shell. */}
                  <Suspense fallback={<NavLink href={item.href} label={item.label} current={false} />}>
                    <CurrentAwareNavLink href={item.href} label={item.label} />
                  </Suspense>
                </li>
              ))}
            </ul>
            <div className="flex items-center gap-3 text-sm">
              <span>
                {auth.user.displayName}{" "}
                <span className="rounded bg-zinc-100 px-1.5 py-0.5 text-xs text-zinc-600 dark:bg-zinc-800 dark:text-zinc-300">
                  {ROLE_LABELS[auth.user.role]}
                </span>
              </span>
              <button type="button" onClick={handleLogout} className="text-zinc-600 underline hover:text-zinc-950 dark:text-zinc-400 dark:hover:text-white">
                Log out
              </button>
            </div>
          </>
        )}

        {auth.status === "anonymous" && (
          <ul className="ml-auto flex gap-4 text-sm">
            <li>
              <Link href="/login" className="underline">
                Log in
              </Link>
            </li>
            <li>
              <Link href="/register" className="underline">
                Register
              </Link>
            </li>
          </ul>
        )}
      </nav>
    </header>
  );
}

function CurrentAwareNavLink({ href, label }: { href: string; label: string }) {
  return <NavLink href={href} label={label} current={usePathname() === href} />;
}

function NavLink({ href, label, current }: { href: string; label: string; current: boolean }) {
  return (
    <Link
      href={href}
      aria-current={current ? "page" : undefined}
      className="text-zinc-600 hover:text-zinc-950 aria-[current=page]:font-medium aria-[current=page]:text-zinc-950 dark:text-zinc-400 dark:hover:text-white dark:aria-[current=page]:text-white"
    >
      {label}
    </Link>
  );
}
