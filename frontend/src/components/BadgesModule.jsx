import { Calendar, ChevronDown, Lock } from "lucide-react";
import { BADGE_ICONS } from "../utils/badgeIcons";

function BadgeCard({ badge }) {
  const { iconName, name, description, earnedDate, current, target, vehicle } = badge;
  const Icon = BADGE_ICONS[iconName] || BADGE_ICONS.default;
  const remaining = target - current;
  const date = earnedDate && new Date(earnedDate + "T00:00:00").toLocaleDateString("es-ES");
  return (
    <article className="fl-profile-badge">
      <div className="flex w-full items-start justify-between">
        <div className="fl-profile-badge-icon">
          <Icon aria-hidden="true" className={earnedDate ? "size-6" : "size-6 text-muted-foreground"} />
        </div>
        {!earnedDate && <Lock aria-hidden="true" className="size-4 text-muted-foreground" />}
      </div>
      <h4 className="text-sm font-semibold text-foreground">{name}</h4>
      <p className="mt-1.5 grow text-xs leading-relaxed text-muted-foreground">{description}</p>
      {earnedDate ? (
        <div className="fl-profile-badge-date">
          <Calendar aria-hidden="true" className="size-3" />
          <time dateTime={earnedDate}>Obtenido el {date}</time>
        </div>
      ) : (
        <div className="mt-4 w-full space-y-2 text-xs">
          {vehicle && <p className="text-muted-foreground">{vehicle}</p>}
          <div className="flex items-center justify-between gap-2 tabular-nums">
            <span className="font-semibold">{current} / {target}{iconName === "leaf" && " pasos"}</span>
            <span className="text-muted-foreground">
              {remaining === 0 ? "Objetivo cumplido" : remaining === 1 ? "Falta 1" : "Faltan " + remaining}
            </span>
          </div>
          <div role="progressbar" aria-label={name} aria-valuenow={current} aria-valuemin={0}
            aria-valuemax={target} className="h-2 overflow-hidden rounded-full bg-foreground/10">
            <div className="h-full rounded-full bg-teal-500" style={{ width: (100 * current / target) + "%" }} />
          </div>
        </div>
      )}
    </article>
  );
}

export default function BadgesModule({ badges }) {
  const earned = badges.filter(b => b.earnedDate);
  const locked = badges.filter(b => !b.earnedDate).sort((a, b) => b.current / b.target - a.current / a.target);
  return (
    <div className="space-y-6">
      <div>
        <h3 className="mb-3 text-sm font-semibold">Desbloqueados · {earned.length} de {badges.length}</h3>
        {earned.length ? (
          <div className="fl-profile-badges">
            {earned.map(b => <BadgeCard key={b.iconName} badge={b} />)}
          </div>
        ) : <p className="text-sm text-muted-foreground">Registra tu primer repostaje o recarga para conseguir «En marcha».</p>}
      </div>
      {locked.length ? (
        <details className="group">
          <summary className="flex min-h-11 cursor-pointer list-none items-center gap-2 rounded-lg text-sm font-semibold hover:text-teal-500 focus-visible:outline-2 focus-visible:outline-teal-500 [&::-webkit-details-marker]:hidden">
            <Lock aria-hidden="true" className="size-4" />
            Logros bloqueados · {locked.length}
            <ChevronDown aria-hidden="true" className="ml-auto size-5 group-open:rotate-180" />
          </summary>
          <p className="mb-4 mt-1 text-sm text-muted-foreground">
            Cada logro muestra el avance del vehículo más cercano a la meta.
          </p>
          <div className="fl-profile-badges">
            {locked.map(b => <BadgeCard key={b.iconName} badge={b} />)}
          </div>
        </details>
      ) : <p className="text-sm font-semibold">¡Has conseguido todos los logros!</p>}
    </div>
  );
}
