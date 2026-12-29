import { sessionIdentity } from "../utils/authStorage";
import { Outlet } from "react-router-dom";
import { hasSession, useAuth } from "../context/auth";
import AppShell from "./AppShell";

export default function OptionalAppLayout() {
  const { session, ready } = useAuth();
  if (!ready) return <p role="status" className="p-6">Comprobando sesión…</p>;
  return hasSession(session) ? <AppShell key={sessionIdentity(session)} /> : <Outlet />;
}
