"use client";

import { createContext, useContext, useEffect, useState } from "react";
import type { ReactNode } from "react";
import { FormError } from "./form";
import type { CampusConfig } from "@/lib/config";
import { fetchConfig } from "@/lib/config";

const ConfigContext = createContext<CampusConfig | null>(null);

type State = { config: CampusConfig | null; error: unknown; attempt: number };

/**
 * Loads the campus settings once and renders the app only when they are there, so every component
 * can rely on them (one small request; without the backend nothing works anyway).
 */
export function ConfigProvider({ children }: { children: ReactNode }) {
  const [state, setState] = useState<State>({ config: null, error: null, attempt: 0 });

  useEffect(() => {
    const controller = new AbortController();
    fetchConfig(controller.signal)
      .then((config) => setState((s) => ({ ...s, config, error: null })))
      .catch((error: unknown) => {
        if (!controller.signal.aborted) {
          setState((s) => ({ ...s, error }));
        }
      });
    return () => controller.abort();
  }, [state.attempt]);

  if (state.config) {
    return <ConfigContext value={state.config}>{children}</ConfigContext>;
  }
  if (state.error) {
    return (
      <div className="mx-auto flex max-w-md flex-col gap-3 px-6 py-16">
        <FormError error={state.error} />
        <button type="button" className="self-start underline" onClick={() => setState((s) => ({ ...s, error: null, attempt: s.attempt + 1 }))}>
          Try again
        </button>
      </div>
    );
  }
  return (
    <p role="status" className="px-6 py-16 text-center text-zinc-500">
      Loading…
    </p>
  );
}

export function useCampusConfig(): CampusConfig {
  const config = useContext(ConfigContext);
  if (!config) {
    throw new Error("useCampusConfig must be used inside <ConfigProvider>");
  }
  return config;
}
