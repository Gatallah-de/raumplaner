"use client";

import { useEffect, useState } from "react";
import type { FormEvent } from "react";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { useAuth } from "@/components/auth-provider";
import { FormError, SubmitButton, TextField, fieldError } from "@/components/form";
import { safeNextPath } from "@/lib/auth";

export function LoginForm({ next }: { next: string | null }) {
  const auth = useAuth();
  const router = useRouter();
  const target = safeNextPath(next);
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState<unknown>(null);
  const [pending, setPending] = useState(false);

  // Already logged in (e.g. opened /login in a second tab): go straight on.
  useEffect(() => {
    if (auth.status === "authenticated") {
      router.replace(target);
    }
  }, [auth.status, router, target]);

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setPending(true);
    setError(null);
    try {
      await auth.login(email, password);
      router.replace(target);
    } catch (e) {
      setError(e);
      setPending(false);
    }
  }

  return (
    <form onSubmit={handleSubmit} className="flex flex-col gap-4" aria-label="Log in">
      <FormError error={error} />
      <TextField
        label="Email"
        type="email"
        autoComplete="username"
        required
        value={email}
        onChange={(e) => setEmail(e.target.value)}
        error={fieldError(error, "email")}
      />
      <TextField
        label="Password"
        type="password"
        autoComplete="current-password"
        required
        value={password}
        onChange={(e) => setPassword(e.target.value)}
        error={fieldError(error, "password")}
      />
      <SubmitButton pending={pending}>Log in</SubmitButton>
      <p className="text-sm text-zinc-600 dark:text-zinc-400">
        No account yet?{" "}
        <Link href="/register" className="underline">
          Register
        </Link>
      </p>
    </form>
  );
}

/** Reads ?next= from the URL. Must be inside <Suspense> (see the login page). */
export function LoginFormFromUrl() {
  return <LoginForm next={useSearchParams().get("next")} />;
}
