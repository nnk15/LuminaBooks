import {
  createContext,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from "react";
import {
  AUTH_CLEARED_EVENT,
  clearAuthSession,
  getAuthToken,
  getStoredUser,
  setAuthSession,
} from "../lib/authStorage";
import type { User } from "../types";

interface AuthContextValue {
  user: User | null;
  isAuthenticated: boolean;
  login: (user: User, token: string, role?: string) => void;
  logout: () => void;
}

const AuthContext = createContext<AuthContextValue | undefined>(undefined);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(() => getStoredUser());
  const [token, setToken] = useState<string>(() => getAuthToken());

  useEffect(() => {
    const syncAuth = () => {
      setUser(getStoredUser());
      setToken(getAuthToken());
    };

    window.addEventListener(AUTH_CLEARED_EVENT, syncAuth);
    window.addEventListener("storage", syncAuth);
    return () => {
      window.removeEventListener(AUTH_CLEARED_EVENT, syncAuth);
      window.removeEventListener("storage", syncAuth);
    };
  }, []);

  const isAuthenticated = useMemo(() => Boolean(user && token), [user, token]);

  const login = (authenticatedUser: User, nextToken: string, role?: string) => {
    setAuthSession(authenticatedUser, nextToken, role);
    setUser(authenticatedUser);
    setToken(getAuthToken());
  };

  const logout = () => {
    clearAuthSession();
    setUser(null);
    setToken("");
  };

  return (
    <AuthContext.Provider value={{ user, isAuthenticated, login, logout }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error("useAuth must be used within AuthProvider");
  }
  return context;
}
