"use client";

import { useState } from "react";

/**
 * A button that asks once more before doing something that cannot be undone. Inline instead of
 * window.confirm(), so it is styled, accessible and testable. Errors go to `onError`.
 */
export function ConfirmButton({
  label,
  question,
  confirmLabel,
  onConfirm,
  onError,
}: {
  label: string;
  question: string;
  confirmLabel: string;
  onConfirm: () => Promise<void>;
  onError: (error: unknown) => void;
}) {
  const [state, setState] = useState<"idle" | "confirming" | "pending">("idle");

  async function confirm() {
    setState("pending");
    try {
      await onConfirm();
    } catch (error) {
      onError(error);
    } finally {
      setState("idle");
    }
  }

  if (state === "idle") {
    return (
      <button type="button" className="text-sm text-red-700 underline dark:text-red-400" onClick={() => setState("confirming")}>
        {label}
      </button>
    );
  }
  return (
    <span role="group" aria-label={question} className="flex flex-wrap items-center gap-2 text-sm">
      <span>{question}</span>
      <button
        type="button"
        disabled={state === "pending"}
        className="rounded bg-red-700 px-2 py-1 font-medium text-white hover:bg-red-800 disabled:opacity-60"
        onClick={confirm}
      >
        {state === "pending" ? "Please wait…" : confirmLabel}
      </button>
      <button type="button" disabled={state === "pending"} className="underline" onClick={() => setState("idle")}>
        Keep
      </button>
    </span>
  );
}
