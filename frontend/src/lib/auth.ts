import { api } from "./api";

export type Role = "STUDENT" | "STAFF" | "ADMIN";

export type User = {
  id: number;
  email: string;
  displayName: string;
  role: Role;
};

export const ROLE_LABELS: Record<Role, string> = {
  STUDENT: "Student",
  STAFF: "Staff",
  ADMIN: "Admin",
};

export function fetchCurrentUser(signal?: AbortSignal): Promise<User> {
  return api<User>("/api/auth/me", { signal });
}

export function login(email: string, password: string): Promise<User> {
  return api<User>("/api/auth/login", { method: "POST", body: { email, password } });
}

export function register(email: string, password: string, displayName: string): Promise<User> {
  return api<User>("/api/auth/register", { method: "POST", body: { email, password, displayName } });
}

export function logout(): Promise<void> {
  return api("/api/auth/logout", { method: "POST" });
}

/**
 * Where to go after login. Only paths on this site are allowed, so a crafted link like
 * /login?next=https://evil.example cannot send people elsewhere (open redirect).
 */
export function safeNextPath(next: string | null | undefined): string {
  if (!next || !next.startsWith("/") || next.startsWith("//") || next.startsWith("/\\")) {
    return "/";
  }
  return next;
}
