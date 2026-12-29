const key = "fuelytics:analytics:v1";
const lifetime = 180 * 86_400_000;
let blocked = false;

export function analyticsChoice() {
  if (blocked) return "blocked";
  try {
    const raw = window.localStorage.getItem(key);
    if (!raw) return null;
    const { enabled, at } = JSON.parse(raw);
    const age = Date.now() - at;
    if (typeof enabled !== "boolean" || !Number.isFinite(at) || age < 0 || age >= lifetime) return null;
    return enabled ? "accepted" : "rejected";
  } catch {
    return null;
  }
}

export function chooseAnalytics(enabled) {
  try {
    window.localStorage.setItem(key, JSON.stringify({ enabled, at: Date.now() }));
    blocked = false;
  } catch {
    blocked = true;
    // On quota errors, try to remove any earlier opt-in as well.
    try { window.localStorage.removeItem(key); } catch { /* Storage is unavailable. */ }
  }
  window.dispatchEvent(new Event("fuelytics:analytics-change"));
}

export function observeAnalyticsChoice(callback) {
  window.addEventListener("storage", callback);
  window.addEventListener("fuelytics:analytics-change", callback);
  return () => {
    window.removeEventListener("storage", callback);
    window.removeEventListener("fuelytics:analytics-change", callback);
  };
}

export function publicAnalyticsPath(pathname) {
  return pathname === "/" || pathname === "/gas-stations";
}

// The provider's script can remain loaded after navigating or revoking consent.
export function filterPageview(event) {
  if (event.type !== "pageview" || analyticsChoice() !== "accepted") return null;
  const url = new URL(event.url, window.location.origin);
  if (url.origin !== window.location.origin || !publicAnalyticsPath(url.pathname)) return null;
  return { ...event, url: url.origin + url.pathname };
}
