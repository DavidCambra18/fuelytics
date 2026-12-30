import { Buffer } from "node:buffer";
import process from "node:process";
import test from "node:test";
import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import { localDate } from "../src/utils/localDate.js";
import { tripEstimate } from "../src/utils/tripEstimate.js";
import { getPageNumbers } from "../src/utils/pagination.js";
import { getQuantityUnit, getOdometerUnit } from "../src/utils/vehicleLabels.js";
import { retireLegacyAuth, observeSession, scheduleSessionCheck, sessionIdentity } from "../src/utils/authStorage.js";

function storage() {
  const values = new Map();
  return { getItem: (key) => values.get(key) ?? null, setItem: (key, value) => values.set(key, value), removeItem: (key) => values.delete(key), clear: () => values.clear() };
}

test("fecha local a medianoche en España conserva el día y funciona en cambios de año", () => {
  const previous = process.env.TZ;
  try {
    process.env.TZ = "Europe/Madrid";
    assert.equal(localDate(new Date("2026-10-25T00:30:00+02:00")), "2026-10-25");
    assert.equal(localDate(new Date("2027-01-01T00:30:00+01:00")), "2027-01-01");
    assert.equal(localDate(new Date("2026-03-29T03:30:00+02:00")), "2026-03-29");
  } finally { if (previous === undefined) delete process.env.TZ; else process.env.TZ = previous; }
});

test("calculadora conserva las fórmulas y rechaza negativos, fracciones de persona y valores no finitos", () => {
  const values = { distance: "450", consumption: "6.5", fuelPrice: "1.659", people: "3" };
  const result = tripEstimate(values);
  assert.equal(result.valid, true);
  assert.equal(result.estimatedLiters, 29.25);
  assert.equal(result.totalCost, 29.25 * 1.659);
  assert.equal(result.costPerPerson, result.totalCost / 3);
  for (const [field, bad] of [["distance", "-1"], ["consumption", "-1"], ["fuelPrice", "Infinity"], ["people", "0"], ["people", "1.5"], ["people", "-1"]]) {
    const invalid = tripEstimate({ ...values, [field]: bad });
    assert.equal(invalid.valid, false);
    assert.ok(invalid.errors[field]);
    assert.equal(invalid.totalCost, null);
  }
  assert.equal(tripEstimate({ ...values, distance: "" }).totalCost, null);
  assert.equal(tripEstimate({ ...values, distance: "0" }).totalCost, 0);
});

test("paginación de historiales grandes mantiene controles acotados y las páginas extremas", () => {
  assert.deepEqual(getPageNumbers(1, 1), [1]);
  const numbers = getPageNumbers(10000, 5000);
  assert.equal(numbers.length, 7);
  assert.deepEqual(numbers, [1, 4998, 4999, 5000, 5001, 5002, 10000]);
});

test("unidades de energía y trabajo mantienen litros, kg, kWh, km y horas", () => {
  assert.equal(getQuantityUnit("electric"), "kWh"); assert.equal(getQuantityUnit("gnc"), "kg");
  assert.equal(getQuantityUnit("hydrogen"), "kg"); assert.equal(getQuantityUnit("diesel"), "L");
  assert.equal(getOdometerUnit("agricultural"), "h"); assert.equal(getOdometerUnit("car"), "km");
});

test("las otras pestañas vuelven a consultar la sesión sin recibir credenciales", () => {
  const target = new EventTarget();
  let calls = 0;
  const unsubscribe = observeSession(target, () => calls++);
  const dispatch = key => target.dispatchEvent(Object.assign(new Event("storage"), { key }));
  dispatch("sidebar"); dispatch("fuelytics:session-change"); dispatch(null);
  unsubscribe(); dispatch("fuelytics:session-change");
  assert.equal(calls, 2);
});

test("la API usa cookies, exige la cabecera web y descarta respuestas antiguas", async () => {
  const source = (await readFile(new URL("../src/services/api.js", import.meta.url), "utf8")).replace('import { API_BASE } from "../config/api";', 'const API_BASE = "";');
  const { apiFetch, bindSession } = await import(`data:text/javascript;base64,${Buffer.from(source).toString("base64")}`);
  const previous = { window: globalThis.window, fetch: globalThis.fetch };
  try {
    globalThis.window = new EventTarget();
    let unauthorized = 0, finish;
    window.addEventListener("fuelytics:unauthorized", () => unauthorized++);
    globalThis.fetch = async (_, options) => {
      assert.equal(options.credentials, "include");
      assert.equal(options.headers.get("X-Fuelytics"), "web");
      assert.equal(options.headers.has("Authorization"), false);
      return new Promise(resolve => { finish = resolve; });
    };
    bindSession(1);
    const pending = apiFetch("/api/vehicles");
    bindSession(2);
    finish(new Response(null, { status: 401 })); await pending;
    assert.equal(unauthorized, 0);
    const rejected = apiFetch("/api/vehicles");
    finish(new Response(null, { status: 401 })); await rejected;
    assert.equal(unauthorized, 1);
    const unlocks = [];
    window.addEventListener("fuelytics:badges", event => unlocks.push(event.detail));
    const headers = { "X-Fuelytics-Badge": "En+marcha, Con+previsi%C3%B3n" };
    const old = apiFetch("/api/badges/progress", { method: "POST" });
    bindSession(3);
    finish(new Response(null, { headers })); await old;
    assert.deepEqual(unlocks, []);
    const current = apiFetch("/api/badges/progress", { method: "POST" });
    finish(new Response(null, { headers })); await current;
    assert.deepEqual(unlocks, [["En marcha", "Con previsión"]]);
    await assert.rejects(apiFetch("https://example.com/api/vehicles"));
  } finally {
    for (const [key, value] of Object.entries(previous)) { if (value === undefined) delete globalThis[key]; else globalThis[key] = value; }
  }
});

test("los cambios de cuenta reinician el contexto privado, los de nombre no", () => {
  assert.equal(sessionIdentity({userId: 1}), sessionIdentity({userId: 1, username: "otro"}));
  assert.notEqual(sessionIdentity({userId: 1}), sessionIdentity({userId: 2}));
});

test("una sesión de 30 días se vuelve a consultar sin desbordar el temporizador", (t) => {
  t.mock.timers.enable({ apis: ["Date", "setTimeout"] });
  const duration = 30 * 86_400_000;
  let checks = 0;
  const cancel = scheduleSessionCheck(globalThis, Date.now() + duration, () => checks++);
  t.mock.timers.tick(2_147_483_647);
  assert.equal(checks, 0);
  t.mock.timers.tick(duration - 2_147_483_647);
  assert.equal(checks, 1);
  cancel();
  const stop = scheduleSessionCheck(globalThis, Date.now() + duration, () => checks++);
  t.mock.timers.tick(2_147_483_647);
  stop();
  t.mock.timers.tick(duration);
  assert.equal(checks, 1);
});

test("el arranque retira tokens antiguos y conserva las preferencias", () => {
  const local = storage();
  local.setItem("token", "legacy"); local.setItem("username", "old"); local.setItem("sidebar", "collapsed");
  retireLegacyAuth(local);
  assert.equal(local.getItem("token"), null);
  assert.equal(local.getItem("username"), null);
  assert.equal(local.getItem("sidebar"), "collapsed");
});
