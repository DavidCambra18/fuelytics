import { localDate } from "./localDate.js";

// Keep calendar days in local time, including weeks with a daylight saving change.
const asDate = (day) => new Date(`${day}T12:00:00`);
const mondayOffset = (date) => (date.getDay() + 6) % 7;

export function shiftMonth(day, offset) {
  const date = asDate(day);
  const originalDay = date.getDate();
  date.setMonth(date.getMonth() + offset + 1, 0);
  date.setDate(Math.min(originalDay, date.getDate()));
  return localDate(date);
}

export function monthGrid(firstDay) {
  const date = asDate(firstDay);
  const offset = mondayOffset(date);
  const month = date.getMonth();
  return Array.from({ length: 42 }, (_, index) => {
    if (index < offset || date.getMonth() !== month) return null;
    const day = localDate(date);
    date.setDate(date.getDate() + 1);
    return day;
  });
}

export function moveCalendarDay(day, key, shift = false) {
  if (key === "PageUp") return shiftMonth(day, shift ? -12 : -1);
  if (key === "PageDown") return shiftMonth(day, shift ? 12 : 1);
  const date = asDate(day);
  const offset = mondayOffset(date);
  const days = { ArrowLeft: -1, ArrowRight: 1, ArrowUp: -7, ArrowDown: 7, Home: -offset, End: 6 - offset };
  if (!Object.hasOwn(days, key)) return null;
  date.setDate(date.getDate() + days[key]);
  return localDate(date);
}

export function pickCalendarDay(range, side, day) {
  // With a completed period, a new click starts a fresh selection.
  if (!side) return { from: day, to: "" };
  const { from, to } = { ...range, [side]: day };
  return from && to && from > to ? { from: to, to: from } : { from, to };
}
