import { useCallback, useEffect, useRef, useState } from "react";
import { useNavigate } from "react-router-dom";
import { Bell, Trophy, UserPlus, Users, Wrench, X } from "lucide-react";
import useDialogAccessibility from "../hooks/useDialogAccessibility";
import { apiJson } from "../services/api";
import ViewportPortal from "./ViewportPortal";

const endpoint = "/api/notifications";
const dateFormat = new Intl.DateTimeFormat("es-ES", { dateStyle: "short", timeStyle: "short" });
const display = {
  BADGE_EARNED: {
    Icon: Trophy,
    message: ({ label }) => `Has desbloqueado el logro «${label}»`,
    destination: () => "/my-profile#logros",
  },
  FRIEND_REQUEST: {
    Icon: UserPlus,
    message: ({ label }) => `${label} te ha enviado una solicitud de amistad`,
    destination: ({ referenceId }) => `/friends#solicitud-${referenceId}`,
  },
  FRIEND_ACCEPTED: {
    Icon: Users,
    message: ({ label }) => `${label} ha aceptado tu solicitud de amistad`,
    destination: ({ label }) => `/users/${encodeURIComponent(label)}`,
  },
  MAINTENANCE_DUE: {
    Icon: Wrench,
    message: ({ label, overdue }) => overdue ? `Mantenimiento vencido: ${label}` : `Próximo mantenimiento: ${label}`,
    destination: ({ vehicleId, referenceId }) => `/vehicles/${vehicleId}/reminders#recordatorio-${referenceId}`,
  },
};

export default function NotificationBell({ mobile, expanded }) {
  const navigate = useNavigate();
  const [open, setOpen] = useState(false);
  const [inbox, setInbox] = useState(null);
  const [loadError, setLoadError] = useState(false);
  const [actionError, setActionError] = useState(false);
  const [saving, setSaving] = useState(false);
  const [page, setPage] = useState(1);
  const [unlocks, setUnlocks] = useState([]);
  const request = useRef(null);
  const { dialogRef, titleId, close } = useDialogAccessibility(open, () => { setOpen(false); setPage(1); });
  const unreadCount = inbox?.unreadCount ?? 0;

  const refresh = useCallback(async () => {
    request.current?.abort();
    const controller = new AbortController();
    request.current = controller;
    try {
      const data = await apiJson(`${endpoint}?page=${page}`, { signal: controller.signal });
      if (!controller.signal.aborted) {
        if (!data.items.length && page > 1) setPage(page - 1);
        setInbox(data);
        setLoadError(false);
      }
    } catch {
      if (!controller.signal.aborted) setLoadError(true);
    }
  }, [page]);

  useEffect(() => {
    const refreshVisible = () => {
      if (document.visibilityState === "visible") void refresh();
    };
    refreshVisible();
    const timer = window.setInterval(refreshVisible, 60_000);
    document.addEventListener("visibilitychange", refreshVisible);
    return () => {
      request.current?.abort();
      window.clearInterval(timer);
      document.removeEventListener("visibilitychange", refreshVisible);
    };
  }, [refresh]);

  useEffect(() => {
    function onBadges({ detail }) {
      setUnlocks(previous => [...new Set([...previous, ...detail])]);
      void refresh();
    }
    window.addEventListener("fuelytics:badges", onBadges);
    return () => window.removeEventListener("fuelytics:badges", onBadges);
  }, [refresh]);

  useEffect(() => {
    if (!unlocks.length) return;
    const timeout = window.setTimeout(() => setUnlocks([]), 6000);
    return () => window.clearTimeout(timeout);
  }, [unlocks]);

  async function markRead(path, destination) {
    setSaving(true);
    setActionError(false);
    try {
      await apiJson(path, { method: "PUT" });
      await refresh();
      if (destination) {
        setOpen(false);
        navigate(destination);
      }
    } catch {
      setActionError(true);
    } finally {
      setSaving(false);
    }
  }

  return (
    <>
      <button
        type="button"
        className={mobile ? "app-mobile-link" : "app-nav-link app-notification-trigger w-full"}
        aria-label={unreadCount ? `Notificaciones, ${unreadCount} sin leer` : "Notificaciones"}
        aria-haspopup="dialog"
        aria-expanded={open}
        title="Notificaciones"
        onClick={() => {
          setOpen(true);
          setActionError(false);
          if (page === 1) void refresh();
          else setPage(1);
        }}
      >
        <span className="relative shrink-0">
          <Bell className="h-5 w-5" aria-hidden="true" />
          {unreadCount > 0 && (
            <span aria-hidden="true" className="absolute -right-2 -top-2 min-w-4 rounded-full bg-teal-300 px-1 text-center text-[10px] font-bold leading-4 text-slate-950">
              {unreadCount > 99 ? "99+" : unreadCount}
            </span>
          )}
        </span>
        {mobile ? <span>Avisos</span> : expanded ? <span>Notificaciones</span> : null}
      </button>

      <ViewportPortal>
        <div role="status" aria-live="polite" aria-atomic="true"
          className="pointer-events-none fixed inset-x-4 top-5 z-[80] sm:left-auto sm:right-6 sm:w-96">
          {unlocks.length > 0 && (
            <div className="pointer-events-auto flex items-start gap-3 rounded-2xl border border-amber-300/25 bg-popover p-4 text-foreground shadow-xl">
              <Trophy aria-hidden="true" className="mt-0.5 size-5 shrink-0 text-amber-300" />
              <div className="grow">
                <p className="text-sm font-semibold">{unlocks.length === 1 ? "¡Logro desbloqueado!" : "¡" + unlocks.length + " logros desbloqueados!"}</p>
                <p className="mt-1 text-sm text-muted-foreground">{unlocks.join(" · ")}</p>
              </div>
              <button type="button" aria-label="Cerrar aviso de logros" className="-m-2 p-2" onClick={() => setUnlocks([])}>
                <X aria-hidden="true" className="size-4" />
              </button>
            </div>
          )}
        </div>
      </ViewportPortal>

      {open && (
        <ViewportPortal>
          <div className="fixed inset-0 z-[70] flex items-end justify-center bg-slate-950/70 p-3 sm:items-center"
            onMouseDown={(event) => { if (event.target === event.currentTarget) close(); }}>
            <section ref={dialogRef} role="dialog" aria-modal="true" aria-labelledby={titleId} tabIndex={-1}
              className="flex max-h-[85dvh] w-full max-w-md flex-col rounded-3xl border border-white/10 bg-popover text-foreground shadow-xl">
              <header className="flex items-center justify-between gap-3 px-5 pt-4">
                <h2 id={titleId} className="text-xl font-semibold">Notificaciones</h2>
                <button type="button" onClick={close} aria-label="Cerrar notificaciones"
                  className="grid h-11 w-11 place-items-center rounded-full border border-white/10">
                  <X className="h-5 w-5" aria-hidden="true" />
                </button>
              </header>
              {unreadCount > 0 && (
                <button type="button" disabled={saving} onClick={() => void markRead(`${endpoint}/read`)}
                  className="mx-5 mb-2 self-start rounded-md text-sm font-medium text-teal-300 hover:underline disabled:opacity-60">
                  Marcar todas como leídas
                </button>
              )}
              {loadError && <p role="status" className="px-5 py-3 text-sm text-muted-foreground">No se han podido cargar los avisos. <button type="button" onClick={refresh} className="text-teal-300 underline">Reintentar</button></p>}
              {actionError && <p role="alert" className="px-5 py-3 text-sm text-rose-200">No se ha podido marcar el aviso como leído. Inténtalo de nuevo.</p>}
              {!inbox && !loadError && <p role="status" className="px-5 py-5 text-sm text-muted-foreground">Cargando avisos…</p>}
              {inbox?.items.length === 0 && <p className="px-5 py-5 text-sm text-muted-foreground">Todavía no tienes notificaciones.</p>}
              <ul key={inbox?.page} className="min-h-0 space-y-1 overflow-y-auto p-3">
                {inbox?.items.map((notice) => {
                  const kind = display[notice.type];
                  if (!kind) return null;
                  const { Icon, message, destination } = kind;
                  return (
                    <li key={notice.id}>
                      <button type="button" disabled={saving}
                        onClick={() => {
                          const path = destination(notice);
                          if (notice.readAt) {
                            setOpen(false);
                            navigate(path);
                          } else {
                            void markRead(`${endpoint}/${notice.id}/read`, path);
                          }
                        }}
                        className={`flex w-full items-start gap-3 rounded-xl px-3 py-3 text-left hover:bg-white/10 ${notice.readAt ? "" : "bg-teal-400/10"}`}>
                        <Icon className="mt-0.5 h-5 w-5 shrink-0 text-teal-300" aria-hidden="true" />
                        <span className="min-w-0 flex-1">
                          <span className="block break-words text-sm">{message(notice)}</span>
                          <time dateTime={notice.createdAt} className="mt-1 block text-xs text-muted-foreground">
                            {dateFormat.format(new Date(notice.createdAt))}
                          </time>
                        </span>
                        {!notice.readAt && <span className="mt-1.5 h-2 w-2 shrink-0 rounded-full bg-teal-300"><span className="sr-only">Sin leer</span></span>}
                      </button>
                    </li>
                  );
                })}
              </ul>
              {(page > 1 || inbox?.hasNext) && (
                <nav aria-label="Páginas de avisos" className="flex items-center justify-between border-t px-5 py-3 text-sm">
                  <button type="button" className="text-teal-300 disabled:opacity-40" disabled={page === 1 || saving}
                    onClick={() => setPage(page - 1)}>Anteriores</button>
                  <span aria-live="polite">Página {inbox?.page}</span>
                  <button type="button" className="text-teal-300 disabled:opacity-40" disabled={!inbox?.hasNext || page !== inbox.page || saving}
                    onClick={() => setPage(page + 1)}>Siguientes</button>
                </nav>
              )}
            </section>
          </div>
        </ViewportPortal>
      )}
    </>
  );
}
