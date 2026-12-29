import { sessionIdentity } from "../utils/authStorage";
import { Outlet } from "react-router-dom";
import { hasSession, useAuth } from "../context/auth";
import PublicFooter from "../components/PublicFooter";
import AppShell from "./AppShell";

export default function OptionalAppLayout() {
  const { session, ready } = useAuth();
  if (!ready) return <p role="status" className="p-6">Comprobando sesión…</p>;
  if (hasSession(session)) return <AppShell key={sessionIdentity(session)} />;
  return (
    <div className="fl-app-page">
      <Outlet />
      <PublicFooter />
    </div>
  );
}
