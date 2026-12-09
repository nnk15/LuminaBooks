import type { User } from "../types";

export const AUTH_CLEARED_EVENT = "lumina-auth-cleared";

const LEGACY_TOKEN_KEYS = ["admin_access_token", "accessToken"] as const;

export function normalizeToken(value: string | null | undefined): string {
  if (!value) {
    return "";
  }
  const trimmed = String(value).trim();
  if (!trimmed) {
    return "";
  }
  return trimmed.replace(/^Bearer\s+/i, "");
}

export function getAuthToken(): string {
  const raw =
    localStorage.getItem("token") ??
    localStorage.getItem("admin_access_token") ??
    localStorage.getItem("accessToken");
  return normalizeToken(raw);
}

export function getStoredUser(): User | null {
  const storedUser = localStorage.getItem("user");
  if (!storedUser) {
    return null;
  }
  try {
    const parsed = JSON.parse(storedUser);
    if (parsed && typeof parsed === "object") {
      return parsed as User;
    }
  } catch {
    localStorage.removeItem("user");
  }
  return null;
}

export function normalizeRoleValue(value: unknown): string {
  const raw = Array.isArray(value) ? value[0] : value;
  return String(raw ?? "USER")
    .trim()
    .toUpperCase()
    .replace(/^ROLE_/, "");
}

export function getNormalizedStoredRole(): string {
  const storedRole = localStorage.getItem("role");
  const parsedUser = getStoredUser() as
    | (User & { role?: string; roles?: string[] })
    | null;
  const userRole =
    storedRole ?? parsedUser?.role ?? parsedUser?.roles?.[0] ?? "USER";
  return normalizeRoleValue(userRole);
}

export function setAuthSession(
  user: User,
  token: string,
  explicitRole?: string,
): void {
  const normalizedToken = normalizeToken(token);
  const resolvedRole = normalizeRoleValue(
    explicitRole ??
      (user as User & { role?: string }).role ??
      user.roles?.[0] ??
      "USER",
  );

  if (normalizedToken) {
    localStorage.setItem("token", normalizedToken);
  }
  localStorage.setItem("user", JSON.stringify(user));
  localStorage.setItem("role", resolvedRole);
  for (const legacyKey of LEGACY_TOKEN_KEYS) {
    localStorage.removeItem(legacyKey);
  }
}

export function clearAuthSession(): void {
  localStorage.removeItem("token");
  localStorage.removeItem("user");
  localStorage.removeItem("role");
  for (const legacyKey of LEGACY_TOKEN_KEYS) {
    localStorage.removeItem(legacyKey);
  }
  if (typeof window !== "undefined") {
    window.dispatchEvent(new Event(AUTH_CLEARED_EVENT));
  }
}
