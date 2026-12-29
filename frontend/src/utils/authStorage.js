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
