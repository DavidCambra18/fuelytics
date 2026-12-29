import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { observeSession, retireLegacyAuth, signalSessionChange } from "../utils/authStorage";
import { apiJson, bindSession } from "../services/api";
import { AuthContext, hasSession } from "./auth";

export function AuthProvider({ children }) {
  const [session, setSession] = useState(null);
  const [ready, setReady] = useState(false);
  const generation = useRef(0);

  const apply = useCallback((next) => {
    generation.current++;
    bindSession(next?.userId);
    setSession(next);
    setReady(true);
  }, []);

  const clearAuth = useCallback(() => {
    apply(null);
    signalSessionChange();
  }, [apply]);

  const refresh = useCallback(async (login = false) => {
    const current = ++generation.current;
    try {
      const identity = await apiJson("/api/users/session", { cache: "no-store" });
      if (current !== generation.current) return;
      const next = hasSession(identity) ? identity : null;
      apply(next);
      if (login && !next) throw new Error("No se pudo mantener la sesión. Comprueba los permisos de cookies.");
      if (login) signalSessionChange();
    } catch (error) {
      if (login) throw error;
      if (current === generation.current) apply(null);
    }
  }, [apply]);

  const rename = useCallback((username) => {
    setSession((current) => current && { ...current, username });
    signalSessionChange();
  }, []);

  useEffect(() => {
    try { retireLegacyAuth(localStorage); } catch { /* Storage can be disabled. */ }
    const invalidate = () => { generation.current++; };
    const sync = () => { void refresh(); };
    sync();
    const unsubscribe = observeSession(window, sync);
    window.addEventListener("fuelytics:unauthorized", sync);
    return () => {
      invalidate();
      unsubscribe();
      window.removeEventListener("fuelytics:unauthorized", sync);
    };
  }, [refresh]);

  useEffect(() => {
    if (!session) return;
    const timer = window.setTimeout(() => apply(null), Math.max(session.expiresAt - Date.now(), 0));
    return () => window.clearTimeout(timer);
  }, [session, apply]);

  const value = useMemo(() => ({
    session, ready, username: session?.username || "", rename, refresh, clearAuth,
  }), [session, ready, rename, refresh, clearAuth]);

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
