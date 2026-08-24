import { createContext, useCallback, useContext, useState, type ReactNode } from "react";
import { login as loginRequest, register as registerRequest } from "../api/authApi";
import { setAuthToken } from "../api/client";
import type { LoginRequest, RegisterRequest, RegisterResponse, Role } from "../types/api";

interface AuthUser {
  voterId: string;
  email: string;
  fullName: string;
  role: Role;
}

interface AuthContextValue {
  user: AuthUser | null;
  isAuthenticated: boolean;
  login: (payload: LoginRequest) => Promise<void>;
  register: (payload: RegisterRequest) => Promise<RegisterResponse>;
  logout: () => void;
}

const AuthContext = createContext<AuthContextValue | undefined>(undefined);

// Deliberately in-memory only, not localStorage/sessionStorage — see
// Section 3 of frontend-signing-integration-spec.md. A refresh clears the
// session and requires logging in again; that's an accepted trade-off, not
// an oversight — this is a student/portfolio project where session
// re-entry is cheap and the alternative (persisted JWT) has its own XSS
// exposure surface.
export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<AuthUser | null>(null);

  const login = useCallback(async (payload: LoginRequest) => {
    const res = await loginRequest(payload);
    setAuthToken(res.token);
    setUser({
      voterId: res.voterId,
      email: res.email,
      fullName: res.fullName,
      role: res.role,
    });
  }, []);

  // Registration does NOT log the voter in automatically — the private key
  // reveal screen needs to be shown and acknowledged first (Section 3),
  // so callers should navigate to login only after that's done.
  const register = useCallback((payload: RegisterRequest) => {
    return registerRequest(payload);
  }, []);

  const logout = useCallback(() => {
    setAuthToken(null);
    setUser(null);
  }, []);

  return (
    <AuthContext.Provider value={{ user, isAuthenticated: user !== null, login, register, logout }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error("useAuth must be used within an AuthProvider");
  return ctx;
}
