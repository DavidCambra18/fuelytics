import { sessionIdentity } from "../utils/authStorage";
import { Navigate } from "react-router-dom";
import AppShell from "./AppShell";
import { hasSession, useAuth } from "../context/auth";

export default function ProtectedLayout() {
  const { session, ready } = useAuth();
  if (!ready) return <p role="status" className="p-6">Comprobando sesión…</p>;

  if (!hasSession(session)) {
    return <Navigate to="/login" replace />;
  }

  return <AppShell key={sessionIdentity(session)} />;
}
