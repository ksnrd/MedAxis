import { createContext, useContext, useMemo, useState, type ReactNode } from "react";
import api from "../services/api";
import type { LoginResponse, MedAxisUser } from "../types/auth";

interface AuthContextValue {
  user: MedAxisUser | null;
  token: string | null;
  loading: boolean;
  signIn: (email: string, password: string) => Promise<void>;
  signOut: () => void;
}

const AuthContext = createContext<AuthContextValue | undefined>(undefined);

function readStoredUser(): MedAxisUser | null {
  try {
    const raw = sessionStorage.getItem("medaxis_user");
    return raw ? JSON.parse(raw) as MedAxisUser : null;
  } catch {
    return null;
  }
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [token, setToken] = useState<string | null>(() => sessionStorage.getItem("medaxis_access_token"));
  const [user, setUser] = useState<MedAxisUser | null>(readStoredUser);
  const [loading] = useState(false);

  const signIn = async (email: string, password: string) => {
    const response = await api.post<LoginResponse>("/auth/login", { email: email.trim(), password });
    const result = response.data;
    if (!result.accessToken || !result.user) throw new Error("Invalid login response from MedAxis API.");
    sessionStorage.setItem("medaxis_access_token", result.accessToken);
    sessionStorage.setItem("medaxis_user", JSON.stringify(result.user));
    setToken(result.accessToken);
    setUser(result.user);
  };

  const signOut = () => {
    sessionStorage.removeItem("medaxis_access_token");
    sessionStorage.removeItem("medaxis_user");
    setToken(null);
    setUser(null);
  };

  const value = useMemo(() => ({ user, token, loading, signIn, signOut }), [user, token, loading]);
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const value = useContext(AuthContext);
  if (!value) throw new Error("useAuth must be used inside AuthProvider");
  return value;
}