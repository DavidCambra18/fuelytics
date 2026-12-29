import { useLayoutEffect, useRef, useState } from "react";
import { ArrowRight, ChevronDown, ChevronLeft, ChevronRight, RotateCcw } from "lucide-react";
import useDialogAccessibility from "../hooks/useDialogAccessibility";
import useMediaQuery from "../hooks/useMediaQuery";
import { monthGrid, moveCalendarDay, pickCalendarDay, shiftMonth } from "../utils/calendar";
import { localDate } from "../utils/localDate";
import { Button } from "./ui/button";
import { DialogFrame } from "./ui/dialog-frame";

const weekdays = ["Lu", "Ma", "Mi", "Ju", "Vi", "Sá", "Do"];
const longDate = new Intl.DateTimeFormat("es-ES", { dateStyle: "full" });
const shortDate = new Intl.DateTimeFormat("es-ES", { day: "numeric", month: "short", year: "numeric" });
const monthNames = Array.from({ length: 12 }, (_, i) =>
  new Date(2026, i, 1).toLocaleString("es-ES", { month: "long" }));
const firstOfMonth = day => day.slice(0, 7) + "-01";
const format = (day, formatter) => formatter.format(new Date(`${day}T12:00:00`));
const nextSide = ({ from, to }) => !from ? "from" : !to ? "to" : null;

export default function StatisticsCalendar({ range, initialDay, onApply, onClose }) {
  const { dialogRef, titleId, close } = useDialogAccessibility(true, onClose);
  const twoMonths = useMediaQuery("(min-width: 720px)");
  const today = localDate();
  const [draft, setDraft] = useState(range);
  const [side, setSide] = useState(() => nextSide(range));
  const [hover, setHover] = useState("");
  const [cursor, setCursor] = useState(range.from || range.to || initialDay || today);
  const [first, setFirst] = useState(() => shiftMonth(firstOfMonth(cursor), twoMonths && !range.from ? -1 : 0));
  const months = twoMonths ? [first, shiftMonth(first, 1)] : [first];
  const tabDay = months.includes(firstOfMonth(cursor)) ? cursor : first;
  const preview = hover && side && (draft.from || draft.to) ? pickCalendarDay(draft, side, hover) : draft;
  const focusDay = useRef(false);

  useLayoutEffect(() => {
    if (!focusDay.current) return;
    focusDay.current = false;
    dialogRef.current?.querySelector(`[data-day="${cursor}"]`)?.focus();
  }, [cursor, dialogRef]);

  function reveal(day) {
    const month = firstOfMonth(day);
    if (month < first) setFirst(month);
    if (month > months.at(-1)) setFirst(shiftMonth(month, 1 - months.length));
    setCursor(day);
    setHover("");
  }

  function selectDay(day) {
    const next = pickCalendarDay(draft, side, day);
    setDraft(next);
    setSide(nextSide(next));
    setCursor(day);
    setHover("");
  }

  function handleKey(event, day) {
    const next = moveCalendarDay(day, event.key, event.shiftKey);
    if (!next) return;
    event.preventDefault();
    if (day === next) return;
    focusDay.current = true;
    reveal(next);
  }

  function navigate(offset) {
    setFirst(shiftMonth(first, offset));
    setCursor(shiftMonth(tabDay, offset));
    setHover("");
  }

  function endpoint(key, label, empty) {
    return (
      <button type="button" aria-pressed={side === key} onClick={() => {
        setSide(key);
        if (draft[key]) reveal(draft[key]);
      }}>
        <span>{label}</span>
        <strong>{draft[key] ? format(draft[key], shortDate) : empty}</strong>
      </button>
    );
  }

  function renderMonth(start, index) {
    const month = Number(start.slice(5, 7)) - 1;
    const year = Number(start.slice(0, 4));
    const years = Array.from({ length: 21 }, (_, i) => year + 10 - i);
    return (
      <div className="fl-calendar-month" key={index}>
        <div className="fl-calendar-navigation">
          {index === 0 && <Button type="button" size="icon" variant="ghost" aria-label="Mes anterior" onClick={() => navigate(-1)}><ChevronLeft aria-hidden="true" /></Button>}
          <div className="fl-calendar-caption">
            <label>
              <select aria-label={index ? "Segundo mes" : "Mes"} value={month} onChange={event => navigate(Number(event.target.value) - month)}>
                {monthNames.map((name, i) => <option key={name} value={i}>{name}</option>)}
              </select>
              <ChevronDown size={14} aria-hidden="true" />
            </label>
            <label>
              <select aria-label={index ? "Segundo año" : "Año"} value={year} onChange={event => navigate(12 * (Number(event.target.value) - year))}>
                {years.map(value => <option key={value}>{value}</option>)}
              </select>
              <ChevronDown size={14} aria-hidden="true" />
            </label>
          </div>
          {index === months.length - 1 && <Button type="button" size="icon" variant="ghost" aria-label="Mes siguiente" onClick={() => navigate(1)}><ChevronRight aria-hidden="true" /></Button>}
        </div>
        <div className="fl-calendar-days" role="group" aria-label={`${monthNames[month]} ${year}`} onMouseLeave={() => setHover("")}>
          {weekdays.map(name => <span key={name} aria-hidden="true">{name}</span>)}
          {monthGrid(start).map((day, i) => {
            if (!day) return <span key={i} />;
            const startDay = day === preview.from;
            const endDay = day === preview.to;
            const inside = preview.from && preview.to && day > preview.from && day < preview.to;
            const selected = day === draft.from || day === draft.to || (draft.from && day > draft.from && day < draft.to);
            return (
              <button key={day} type="button" data-day={day} tabIndex={day === tabDay ? 0 : -1}
                aria-label={format(day, longDate)} aria-current={day === today ? "date" : undefined} aria-pressed={!!selected}
                data-edge={startDay && preview.to && !endDay ? "start" : endDay && preview.from && !startDay ? "end" : undefined}
                data-endpoint={startDay || endDay || undefined} data-inside={inside || undefined}
                onPointerEnter={event => { if (event.pointerType === "mouse" && side && (draft.from || draft.to)) setHover(day); }}
                onKeyDown={event => handleKey(event, day)} onClick={() => selectDay(day)}>
                <span>{Number(day.slice(-2))}</span>
              </button>
            );
          })}
        </div>
      </div>
    );
  }

  function apply(value) {
    onApply(value);
    close();
  }

  return (
    <DialogFrame dialogRef={dialogRef} titleId={titleId} title="Seleccionar periodo" onClose={close} className="fl-calendar">
      <div className="fl-calendar-range" aria-live="polite">
        {endpoint("from", "Desde", "Primer registro")}
        <ArrowRight size={16} aria-hidden="true" />
        {endpoint("to", "Hasta", "Último registro")}
      </div>
      <div className="fl-calendar-months">{months.map(renderMonth)}</div>
      <div className="fl-dialog-footer">
        <Button type="button" variant="ghost" disabled={!draft.from && !draft.to} onClick={() => apply({ from: "", to: "" })}>
          <RotateCcw aria-hidden="true" />Limpiar
        </Button>
        <Button type="button" disabled={!draft.from && !draft.to} onClick={() => apply(draft)}>Aplicar</Button>
      </div>
    </DialogFrame>
  );
}
