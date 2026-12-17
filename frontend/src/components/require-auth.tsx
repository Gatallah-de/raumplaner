"use client";

import { useEffect } from "react";
import type { ReactNode } from "react";
import { usePathname, useRouter } from "next/navigation";
import { useAuth } from "./auth-provider";
import type { Role } from "@/lib/auth";

/**
 * Shows its children only to logged-in users (with one of `roles`, if given). Others are sent to
 * the login page and come back here afterwards. This is for the user experience only: the backend
 * checks every request itself, so hiding a page is never the security boundary.
 */
export function RequireAuth({ roles, children }: { roles?: Role[]; children: ReactNode }) {
  const auth = useAuth();
  const router = useRouter();
  const pathname = usePathname();

  useEffect(() => {
    if (auth.status === "anonymous") {
      router.replace(`/login?next=${encodeURIComponent(pathname)}`);
    }
  }, [auth.status, pathname, router]);

  if (auth.status !== "authenticated") {
    return <p className="text-zinc-500" role="status">Loading…</p>;
  }
  if (roles && !roles.includes(auth.user.role)) {
    return (
      <div role="alert" className="rounded border border-amber-300 bg-amber-50 p-4 text-amber-900 dark:border-amber-700 dark:bg-amber-950 dark:text-amber-100">
        <h1 className="font-semibold">No access</h1>
        <p>This page is only available to: {roles.join(", ").toLowerCase()}.</p>
      </div>
    );
  }
  return <>{children}</>;
}
