import { useSyncExternalStore } from "react";
import { Link, useLocation } from "react-router-dom";
import { Analytics } from "@vercel/analytics/react";
import { LEGAL_PAGES } from "../config/legal";
import { analyticsChoice, chooseAnalytics, filterPageview, observeAnalyticsChoice, publicAnalyticsPath } from "../utils/analyticsChoice";
import { Button } from "./ui/button";

export function OptionalAnalytics() {
  const { pathname } = useLocation();
  const choice = useSyncExternalStore(observeAnalyticsChoice, analyticsChoice);
  if (choice !== "accepted" || !publicAnalyticsPath(pathname)) return null;
  // An explicit route disables automatic tracking across the rest of the app.
  return <Analytics route={pathname} path={pathname} beforeSend={filterPageview} />;
}

export function AnalyticsPreferences({ compact = false }) {
  const choice = useSyncExternalStore(observeAnalyticsChoice, analyticsChoice);
  if (compact && (choice === "accepted" || choice === "rejected")) return null;
  return (
    <section className="fl-analytics-choice" aria-label="Preferencias de analítica">
      <div>
        <h2 className="font-semibold">Analítica opcional</h2>
        <p className="mt-1 text-sm leading-6 text-[var(--muted-foreground)]">
          ¿Permites que Fuelytics use Vercel Web Analytics para contar las visitas a Inicio y Gasolineras?{" "}
          {compact ? <>Puedes cambiar tu decisión en la <Link className="fl-policy-link" to={LEGAL_PAGES.cookies.path}>política de cookies</Link>.</> : "Puedes cambiar tu decisión cuando quieras."}
        </p>
        <p role="status" className="mt-1 text-sm text-[var(--accent-foreground)]">
          {choice === "blocked" ? "Tu navegador impide guardar la elección. La analítica está desactivada en esta pestaña."
            : !compact && (choice === "accepted" ? "Analítica activada." : "Analítica desactivada.")}
        </p>
      </div>
      <div className="grid grid-cols-2 gap-2">
        <Button type="button" variant="outline" aria-pressed={choice === "rejected"} onClick={() => chooseAnalytics(false)}>Rechazar</Button>
        <Button type="button" variant="outline" aria-pressed={choice === "accepted"} onClick={() => chooseAnalytics(true)}>Aceptar</Button>
      </div>
    </section>
  );
}
