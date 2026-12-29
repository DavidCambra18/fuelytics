import { createContext, useContext } from "react";

export const AuthContext = createContext(null);

export function hasSession(session) {
  return Boolean(session?.userId && session.expiresAt > Date.now());
}

export function useAuth() {
  const context = useContext(AuthContext);
  if (!context) throw new Error("useAuth must be used within AuthProvider");
  return context;
}
