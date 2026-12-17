"use client";

import { useState } from "react";
import type { FormEvent } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useAuth } from "@/components/auth-provider";
import { FormError, SubmitButton, TextField, fieldError } from "@/components/form";

/** The backend's rule; checked here too so the user gets the hint before submitting. */
export const MIN_PASSWORD_LENGTH = 10;

export function RegisterForm() {
  const auth = useAuth();
  const router = useRouter();
  const [displayName, setDisplayName] = useState("");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [confirm, setConfirm] = useState("");
  const [confirmError, setConfirmError] = useState<string>();
  const [error, setError] = useState<unknown>(null);
  const [pending, setPending] = useState(false);

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (password !== confirm) {
      setConfirmError("The passwords do not match");
      return;
    }
    setConfirmError(undefined);
    setPending(true);
    setError(null);
    try {
      await auth.register(email, password, displayName);
      router.replace("/");
    } catch (e) {
      setError(e);
      setPending(false);
    }
  }

  return (
    <form onSubmit={handleSubmit} className="flex flex-col gap-4" aria-label="Register">
      <FormError error={error} />
      <TextField
        label="Name"
        autoComplete="name"
        required
        maxLength={100}
        value={displayName}
        onChange={(e) => setDisplayName(e.target.value)}
        error={fieldError(error, "displayName")}
      />
      <TextField
        label="Email"
        type="email"
        autoComplete="email"
        required
        value={email}
        onChange={(e) => setEmail(e.target.value)}
        error={fieldError(error, "email")}
      />
      <TextField
        label="Password"
        type="password"
        autoComplete="new-password"
        required
        minLength={MIN_PASSWORD_LENGTH}
        value={password}
        onChange={(e) => setPassword(e.target.value)}
        error={fieldError(error, "password")}
      />
      <TextField
        label="Repeat password"
        type="password"
        autoComplete="new-password"
        required
        value={confirm}
        onChange={(e) => setConfirm(e.target.value)}
        error={confirmError}
      />
      <p className="text-xs text-zinc-500">At least {MIN_PASSWORD_LENGTH} characters. New accounts are student accounts.</p>
      <SubmitButton pending={pending}>Create account</SubmitButton>
      <p className="text-sm text-zinc-600 dark:text-zinc-400">
        Already registered?{" "}
        <Link href="/login" className="underline">
          Log in
        </Link>
      </p>
    </form>
  );
}
