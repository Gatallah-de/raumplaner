"use client";

import { useId } from "react";
import type { InputHTMLAttributes, ReactNode, SelectHTMLAttributes } from "react";
import { ApiError } from "@/lib/api";

const controlClass =
  "rounded border border-zinc-300 bg-white px-3 py-2 aria-invalid:border-red-600 dark:border-zinc-700 dark:bg-zinc-900";

/** Label above, error below, linked for screen readers (aria-invalid + aria-describedby). */
function FieldShell({ label, error, children }: { label: string; error?: string; children: (a11y: { id: string; "aria-invalid"?: true; "aria-describedby"?: string }) => ReactNode }) {
  const id = useId();
  const errorId = `${id}-error`;
  return (
    <div className="flex flex-col gap-1">
      <label htmlFor={id} className="text-sm font-medium">
        {label}
      </label>
      {children({ id, ...(error ? { "aria-invalid": true as const, "aria-describedby": errorId } : {}) })}
      {error && (
        <p id={errorId} className="text-sm text-red-700 dark:text-red-400">
          {error}
        </p>
      )}
    </div>
  );
}

export function TextField({ label, error, ...input }: { label: string; error?: string } & InputHTMLAttributes<HTMLInputElement>) {
  return <FieldShell label={label} error={error}>{(a11y) => <input className={controlClass} {...input} {...a11y} />}</FieldShell>;
}

export function SelectField({
  label,
  error,
  children,
  ...select
}: { label: string; error?: string; children: ReactNode } & SelectHTMLAttributes<HTMLSelectElement>) {
  return (
    <FieldShell label={label} error={error}>
      {(a11y) => (
        <select className={controlClass} {...select} {...a11y}>
          {children}
        </select>
      )}
    </FieldShell>
  );
}

/**
 * The error message for the whole form. Field errors are shown at their fields, so for a
 * validation error with field errors only a short hint appears here.
 */
export function FormError({ error }: { error: unknown }) {
  if (!error) {
    return null;
  }
  const message =
    error instanceof ApiError
      ? error.fieldErrors.length > 0
        ? "Please correct the highlighted fields."
        : error.message
      : "Something went wrong. Please try again.";
  return (
    <div role="alert" className="rounded border border-red-300 bg-red-50 px-3 py-2 text-sm text-red-800 dark:border-red-800 dark:bg-red-950 dark:text-red-200">
      {message}
    </div>
  );
}

/** Field error from the backend, if the error is an ApiError that names this field. */
export function fieldError(error: unknown, field: string): string | undefined {
  return error instanceof ApiError ? error.fieldError(field) : undefined;
}

export function SubmitButton({ pending, children }: { pending: boolean; children: string }) {
  return (
    <button
      type="submit"
      disabled={pending}
      className="rounded bg-zinc-900 px-4 py-2 font-medium text-white hover:bg-zinc-700 disabled:opacity-60 dark:bg-white dark:text-zinc-900 dark:hover:bg-zinc-200"
    >
      {pending ? "Please wait…" : children}
    </button>
  );
}
