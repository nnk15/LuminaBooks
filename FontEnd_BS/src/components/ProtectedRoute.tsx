import { Navigate, Outlet } from "react-router-dom";
import {
  getAuthToken,
  getNormalizedStoredRole,
  normalizeRoleValue,
} from "../lib/authStorage";

interface ProtectedRouteProps {
  allowedRole: string;
}

export function ProtectedRoute({ allowedRole }: ProtectedRouteProps) {
  const token = getAuthToken();
  const normalizedAllowedRole = normalizeRoleValue(allowedRole);
  const normalizedUserRole = getNormalizedStoredRole();

  if (!token) {
    return <Navigate to="/login" replace />;
  }

  if (normalizedUserRole !== normalizedAllowedRole) {
    return <Navigate to="/" replace />;
  }

  return <Outlet />;
}

export function RedirectIfAdmin({ children }: { children: React.ReactNode }) {
  const token = getAuthToken();
  const normalizedUserRole = getNormalizedStoredRole();

  if (token && normalizedUserRole === "ADMIN") {
    return <Navigate to="/admin/dashboard" replace />;
  }

  return <>{children}</>;
}
