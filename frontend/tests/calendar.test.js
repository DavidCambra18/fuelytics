import test from "node:test";
import assert from "node:assert/strict";
import { monthGrid, moveCalendarDay, pickCalendarDay, shiftMonth } from "../src/utils/calendar.js";
import { spendingBreakdown } from "../src/utils/statistics.js";

test("el calendario empieza en lunes y mantiene los días de febrero bisiesto", () => {
  const february = monthGrid("2024-02-01");
  assert.equal(february.length, 42);
  assert.deepEqual(february.slice(0, 4), [null, null, null, "2024-02-01"]);
  assert.equal(february.filter(Boolean).length, 29);
  assert.equal(february[31], "2024-02-29");
  assert.equal(february[32], null);
  assert.equal(monthGrid("2026-03-01")[6], "2026-03-01");
  assert.equal(monthGrid("2026-06-01")[0], "2026-06-01");
});

test("el teclado cruza semanas, meses y años sin saltarse el último día", () => {
  assert.equal(moveCalendarDay("2026-12-31", "ArrowRight"), "2027-01-01");
  assert.equal(moveCalendarDay("2026-03-30", "ArrowLeft"), "2026-03-29");
  assert.equal(moveCalendarDay("2026-03-01", "Home"), "2026-02-23");
  assert.equal(moveCalendarDay("2026-02-28", "End"), "2026-03-01");
  assert.equal(moveCalendarDay("2024-02-29", "PageDown", true), "2025-02-28");
  assert.equal(moveCalendarDay("2024-03-31", "PageUp"), "2024-02-29");
  assert.equal(moveCalendarDay("2026-12-31", "Tab"), null);
  assert.equal(shiftMonth("2026-01-01", -1), "2025-12-01");
});

test("se puede elegir solo un límite, un mismo día o un periodo en orden inverso", () => {
  const empty = { from: "", to: "" };
  const start = "2026-11-25";
  const end = "2026-12-19";
  const first = pickCalendarDay(empty, "from", end);
  assert.deepEqual(first, { from: end, to: "" });
  assert.deepEqual(pickCalendarDay(empty, "to", end), { from: "", to: end });
  assert.deepEqual(pickCalendarDay(first, "to", end), { from: end, to: end });
  const period = pickCalendarDay(first, "to", start);
  assert.deepEqual(period, { from: start, to: end });
  assert.deepEqual(pickCalendarDay(period, null, end), first);
  assert.deepEqual(pickCalendarDay(period, "from", "2026-12-01"), { from: "2026-12-01", to: end });
  assert.deepEqual(empty, { from: "", to: "" });
});

test("el reparto de gastos incluye los dos extremos del calendario", () => {
  const from = pickCalendarDay({ from: "", to: "" }, "from", "2026-11-30");
  const period = pickCalendarDay(from, "to", "2026-12-01");
  const expenses = ["2026-11-29", "2026-11-30", "2026-12-01", "2026-12-02"]
    .map((date, index) => ({ date, type: "repair", cost: 10 ** index }));
  assert.equal(spendingBreakdown([], expenses, period).total, 110);
});
