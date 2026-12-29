// Storage only signals a change. The server is the sole source of session identity.
const key = "fuelytics:session-change";

export function retireLegacyAuth(storage) {
  storage.removeItem("token");
  storage.removeItem("username");
}

export function signalSessionChange() {
  try { localStorage.setItem(key, crypto.randomUUID()); } catch { /* Storage can be disabled. */ }
}

export function observeSession(target, refresh) {
  const sync = (event) => {
    if (event.key === key || event.key === null) refresh();
  };
  target.addEventListener("storage", sync);
  return () => target.removeEventListener("storage", sync);
}

export function sessionIdentity(session) {
  return session?.userId ?? "anonymous";
}

export function scheduleSessionCheck(target, expiresAt, refresh) {
  let timer;
  const check = () => {
    const remaining = expiresAt - Date.now();
    if (remaining <= 0) {
      refresh();
      return;
    }
    // Browser timers are limited to a signed 32-bit delay.
    timer = target.setTimeout(check, Math.min(remaining, 2_147_483_647));
  };
  check();
  return () => target.clearTimeout(timer);
}
