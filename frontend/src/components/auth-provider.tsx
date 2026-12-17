"use client";

import { createContext, useCallback, useContext, useEffect, useMemo, useState } from "react";
import type { ReactNode } from "react";
import { ApiError } from "@/lib/api";
import * as auth from "@/lib/auth";
import type { User } from "@/lib/auth";

export type AuthState =
  | { status: "loading"; user: null }
  | { status: "anonymous"; user: null }
  | { status: "authenticated"; user: User };

type AuthContextValue = AuthState & {
  login: (email: string, password: string) => Promise<User>;
  register: (email: string, password: string, displayName: string) => Promise<User>;
  logout: () => Promise<void>;
};

const AuthContext = createContext<AuthContextValue | null>(null);

/**
 * Knows who is logged in. The backend session cookie is the only source of truth: on load the
 * provider asks /api/auth/me, and login/logout update the state from the backend's answer.
 */
export function AuthProvider({ children }: { children: ReactNode }) {
  const [state, setState] = useState<AuthState>({ status: "loading", user: null });

  useEffect(() => {
    const controller = new AbortController();
    auth
      .fetchCurrentUser(controller.signal)
      .then((user) => setState({ status: "authenticated", user }))
      .catch((error: unknown) => {
        if (controller.signal.aborted) {
          return;
        }
        // 401 means "not logged in". Anything else (e.g. backend down) is treated the same way
        // here; the login form will show the real error when the user tries to log in.
        if (!(error instanceof ApiError) || error.status !== 401) {
          console.warn("Could not load the current user", error);
        }
        setState({ status: "anonymous", user: null });
      });
    return () => controller.abort();
  }, []);

  const login = useCallback(async (email: string, password: string) => {
    const user = await auth.login(email, password);
    setState({ status: "authenticated", user });
    return user;
  }, []);

  const register = useCallback(async (email: string, password: string, displayName: string) => {
    const user = await auth.register(email, password, displayName);
    // Registration does not log in; logging in right away gives the usual session and CSRF setup.
    await login(email, password);
    return user;
  }, [login]);

  const logout = useCallback(async () => {
    try {
      await auth.logout();
    } finally {
      setState({ status: "anonymous", user: null });
    }
  }, []);

  const value = useMemo(() => ({ ...state, login, register, logout }), [state, login, register, logout]);
  return <AuthContext value={value}>{children}</AuthContext>;
}

export function useAuth(): AuthContextValue {
  const value = useContext(AuthContext);
  if (!value) {
    throw new Error("useAuth must be used inside <AuthProvider>");
  }
  return value;
}
