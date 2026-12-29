import assert from "node:assert/strict";
import test from "node:test";
import {
  analyticsChoice, chooseAnalytics, filterPageview, observeAnalyticsChoice,
} from "../src/utils/analyticsChoice.js";

function browser(t) {
  const data = new Map();
  const previous = globalThis.window;
  const target = new EventTarget();
  target.location = { origin: "https://app.example" };
  target.localStorage = {
    getItem: (key) => data.get(key) ?? null,
    setItem: (key, value) => data.set(key, value),
    removeItem: (key) => data.delete(key),
  };
  globalThis.window = target;
  t.after(() => {
    if (previous === undefined) delete globalThis.window;
    else globalThis.window = previous;
  });
  return data;
}

const view = (url) => filterPageview({ type: "pageview", url });

test("la analítica exige una elección afirmativa y se puede revocar sin recargar", (t) => {
  browser(t);
  const choices = [];
  const stop = observeAnalyticsChoice(() => choices.push(analyticsChoice()));
  assert.equal(analyticsChoice(), null);
  assert.equal(view("/"), null);
  chooseAnalytics(true);
  assert.equal(view("/").url, "https://app.example/");
  chooseAnalytics(false);
  assert.equal(view("/"), null);
  stop();
  chooseAnalytics(true);
  assert.deepEqual(choices, ["accepted", "rejected"]);
});

test("solo se miden las dos rutas públicas previstas, sin parámetros ni fragmentos", (t) => {
  browser(t);
  chooseAnalytics(true);
  assert.equal(view("/gas-stations?lat=40&lng=-3#punto").url, "https://app.example/gas-stations");
  for (const path of ["/users/prueba", "/public/vehicles/5", "/vehicles/7", "/login", "/register", "/settings", "https://other.example/"]) {
    assert.equal(view(path), null);
  }
  assert.equal(filterPageview({ type: "event", url: "/" }), null);
});

test("una elección dañada, caducada o imposible de guardar mantiene la analítica apagada", (t) => {
  const data = browser(t);
  chooseAnalytics(true);
  const [key] = data.keys();
  for (const raw of ["{", "null", '{"enabled":"true"}', JSON.stringify({ enabled: true, at: Date.now() - 180 * 86400000 })]) {
    data.set(key, raw);
    assert.equal(view("/"), null);
  }
  chooseAnalytics(true);
  const write = window.localStorage.setItem;
  window.localStorage.setItem = () => { throw new Error("storage disabled"); };
  chooseAnalytics(false);
  assert.equal(analyticsChoice(), "blocked");
  assert.equal(data.size, 0);
  assert.equal(view("/"), null);
  window.localStorage.setItem = write;
  chooseAnalytics(false);
});
