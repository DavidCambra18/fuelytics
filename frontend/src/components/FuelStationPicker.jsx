import { useEffect, useLayoutEffect, useRef, useState } from "react";
import { Check, ChevronDown, Fuel, LocateFixed, MapPin, Pencil, PlugZap, Search, X } from "lucide-react";
import { apiJson } from "../services/api";
import { stationAddress } from "../utils/fuelStation";
import { Button } from "./ui/button";
import { Input } from "./ui/field";
import CustomSelect from "./CustomSelect";

function getPosition() {
  return new Promise((resolve, reject) => {
    if (!navigator.geolocation) {
      reject(new Error("La ubicación no está disponible. Busca por nombre o municipio."));
      return;
    }
    navigator.geolocation.getCurrentPosition(
      ({ coords }) => resolve({ latitude: coords.latitude, longitude: coords.longitude }),
      (error) => reject(new Error(error.code === 1
        ? "Sin permiso de ubicación. Puedes buscar por nombre o municipio."
        : "No se pudo obtener tu ubicación. Prueba a buscar por municipio.")),
      { timeout: 10000, maximumAge: 60000 }
    );
  });
}

function StationText({ station, side }) {
  const subtitle = stationAddress(station) || (station.brand !== station.name && station.brand);
  return (
    <span className="min-w-0 flex-1 text-left [overflow-wrap:anywhere]">
      <span className="block text-sm font-semibold text-foreground">{station.name}</span>
      {subtitle && <span className="mt-0.5 block text-xs leading-5 text-muted-foreground">
        {subtitle}{side && ` · ${side}`}
      </span>}
    </span>
  );
}

function StationSearch({ charging, value, choose, manual, options, failed }) {
  const [query, setQuery] = useState("");
  const [nearby, setNearby] = useState(false);
  const [result, setResult] = useState(null);
  const search = useRef(null);
  const list = useRef(null);
  const text = query.trim();
  const searching = nearby || text.length >= 2;

  useEffect(() => {
    search.current?.setCustomValidity(text ? "Selecciona un resultado, introdúcelo a mano o cancela la búsqueda." : "");
  }, [text]);

  useEffect(() => {
    if (!searching) return;
    const controller = new AbortController();
    const { signal } = controller;
    const timer = setTimeout(async () => {
      try {
        const body = nearby ? await getPosition() : { query: text };
        if (signal.aborted) return;
        const matches = await apiJson("/api/fuelings/stations/search", { method: "POST", body, signal });
        if (!signal.aborted) setResult({ matches });
      } catch (error) {
        if (!signal.aborted) setResult({ error: error.message || "No se pudo realizar la búsqueda." });
      }
    }, nearby ? 0 : 250);
    return () => {
      clearTimeout(timer);
      controller.abort();
    };
  }, [nearby, searching, text]);

  const matches = searching ? result?.matches : options?.recent.map(station => ({ station }));
  let message = "";
  if (searching && !result) message = nearby ? "Buscando a tu alrededor…" : "Buscando gasolineras…";
  else if (searching && result.error) message = result.error;
  else if (searching && !matches.length) message = nearby
    ? "No hay gasolineras a menos de 25 km." : "Sin resultados. Prueba con otro nombre o municipio.";
  else if (!searching && failed) message = "No se pudieron cargar los sitios recientes.";
  else if (!searching && !options) message = "Cargando sitios recientes…";
  else if (!searching && !matches.length) message = charging
    ? "Aquí aparecerán tus últimos puntos de recarga." : "Aquí aparecerán tus últimas gasolineras.";

  function navigate(event) {
    if (event.key === "Enter" && event.target === search.current) {
      event.preventDefault();
      if (matches?.length === 1) choose(matches[0].station);
      else list.current?.querySelector("button")?.focus();
      return;
    }
    if (!["ArrowDown", "ArrowUp"].includes(event.key)) return;
    const items = [...(list.current?.querySelectorAll("button") ?? [])];
    if (!items.length || (event.target !== search.current && !items.includes(event.target))) return;
    event.preventDefault();
    const next = items.indexOf(event.target) + (event.key === "ArrowDown" ? 1 : -1);
    if (next < 0 && search.current) search.current.focus();
    else items[Math.min(items.length - 1, Math.max(next, 0))].focus();
  }

  return (
    <div onKeyDown={navigate}>
      {!charging && (
        <div className="fl-station-search">
          <Search size={18} aria-hidden="true" />
          <Input ref={search} autoFocus type="search" maxLength={100} autoComplete="off"
            aria-label="Buscar gasolinera" placeholder="Nombre, municipio o dirección" value={query}
            onChange={(event) => {
              if (text !== event.target.value.trim() || nearby) setResult(null);
              setQuery(event.target.value);
              setNearby(false);
            }} />
        </div>
      )}
      <div className="fl-station-actions">
        {!charging && (
          <Button type="button" variant="ghost" aria-pressed={nearby}
            onClick={() => { setResult(null); setQuery(""); setNearby(!nearby); }}>
            <LocateFixed aria-hidden="true" />Cerca de mí
          </Button>
        )}
        <Button type="button" variant="ghost" autoFocus={charging} onClick={() => manual(text)}>
          <Pencil aria-hidden="true" />Introducir a mano
        </Button>
      </div>
      <div role="status" className="fl-station-status">
        {message || (nearby ? "A menos de 25 km" : searching ? "Resultados" : "Recientes")}
      </div>
      {!message && (
        <div className="fl-station-list" ref={list}>
          {matches.map(({ station, distanceKm, margin }) => {
            const duplicate = station.id != null && matches.some(({ station: other }) =>
              station.id !== other.id && station.name === other.name && station.address === other.address
              && station.municipality === other.municipality);
            const side = duplicate && ({ D: "Margen derecho", I: "Margen izquierdo" })[margin];
            const selected = value && (station.id != null ? station.id === value.id :
              value.id == null && station.name === value.name && station.brand === value.brand);
            return (
              <button type="button" key={station.id ?? JSON.stringify([station.name, station.brand])}
                className="fl-station-result" onClick={() => choose(station)}>
                <MapPin size={16} aria-hidden="true" />
                <StationText station={station} side={side} />
                {distanceKm != null && (
                  <span className="shrink-0 text-xs tabular-nums text-primary">
                    {distanceKm < 1 ? `${Math.round(distanceKm * 1000)} m` :
                      `${distanceKm.toLocaleString("es-ES", { maximumFractionDigits: 1 })} km`}
                  </span>
                )}
                {selected && <Check size={18} aria-label="Seleccionada" />}
              </button>
            );
          })}
        </div>
      )}
    </div>
  );
}

export default function FuelStationPicker({ value, charging, onChange }) {
  const [mode, setMode] = useState("closed");
  const [options, setOptions] = useState(null);
  const [failed, setFailed] = useState(false);
  const original = useRef(null);
  const toggle = useRef(null);
  const field = useRef(null);
  const open = mode !== "closed";
  const label = charging ? "Punto de recarga" : "Gasolinera";
  const Icon = charging ? PlugZap : Fuel;

  useLayoutEffect(() => {
    if (!open) return;
    const dialog = field.current.closest('[role="dialog"]');
    if (dialog && dialog.getBoundingClientRect().bottom - field.current.getBoundingClientRect().top < 450) {
      field.current.scrollIntoView({ block: "start" });
    }
  }, [open]);

  useEffect(() => {
    if (!open || options) return;
    const controller = new AbortController();
    apiJson(`/api/fuelings/stations?charging=${charging}`, { signal: controller.signal })
      .then(data => { if (!controller.signal.aborted) setOptions(data); })
      .catch(() => { if (!controller.signal.aborted) setFailed(true); });
    return () => controller.abort();
  }, [open, charging, options]);

  function choose(station) {
    onChange(station);
    setMode("closed");
    requestAnimationFrame(() => toggle.current?.focus({ preventScroll: true }));
  }

  function manual(text) {
    const current = value && value.id == null && !text ? value : { name: text, brand: null };
    onChange(current);
    setMode("manual");
  }

  return (
    <div ref={field} className="min-w-0 scroll-mt-5" onKeyDown={(event) => {
      if (open && event.key === "Escape") {
        event.preventDefault();
        event.stopPropagation();
        choose(original.current);
      }
    }}>
      <div className="mb-2 flex items-center justify-between gap-2">
        <span className="fl-label" id="fueling-station-label">{label} (opcional)</span>
        {open && <button type="button" className="fl-station-cancel" aria-label="Cancelar selección"
          onClick={() => choose(original.current)}>Cancelar</button>}
      </div>
      {!open ? (
        <div className="fl-station-choice">
          <button type="button" ref={toggle} id="fueling-station" aria-expanded="false"
            aria-labelledby="fueling-station-label fueling-station" onClick={() => {
              original.current = value;
              setFailed(false);
              setMode("search");
            }}>
            <Icon size={18} aria-hidden="true" />
            {value ? <StationText station={value} /> :
              <span className="min-w-0 flex-1 text-left text-muted-foreground">
                {charging ? "Elegir punto de recarga" : "Buscar gasolinera"}
              </span>}
            <ChevronDown size={17} aria-hidden="true" />
          </button>
          {value && <Button type="button" size="icon" variant="ghost" aria-label={`Quitar ${label.toLowerCase()}`}
            onClick={() => choose(null)}><X aria-hidden="true" /></Button>}
        </div>
      ) : (
        <div className="fl-station-panel" role="group" aria-labelledby="fueling-station-label">
          {mode === "manual" ? (
            <div className="grid gap-3 p-3">
              <div className="fl-form-grid">
                <div>
                  <label htmlFor="station-name" className="fl-label mb-2 block">Nombre privado</label>
                  <Input id="station-name" autoFocus required maxLength={160} pattern=".*\S.*"
                    placeholder={charging ? "Ej. Garaje de casa" : "Ej. Estación de la autovía"}
                    value={value.name} onChange={(e) => onChange({ ...value, name: e.target.value })} />
                </div>
                <div>
                  <label htmlFor="station-brand" className="fl-label mb-2 block">Marca (opcional)</label>
                  <CustomSelect appearance="atlantic" id="station-brand" value={value.brand || ""}
                    options={[{ value: "", label: "Sin marca" }, ...(options?.brands ?? []).map(brand => ({ label: brand, value: brand }))]}
                    onChange={brand => onChange({ ...value, brand: brand || null })} />
                </div>
              </div>
              <p className="fl-supporting">Solo la marca puede aparecer en tu perfil si lo activas en Privacidad.</p>
              <Button type="button" variant="secondary" className="justify-self-start" disabled={!value.name.trim()}
                onClick={() => choose({ ...value, name: value.name.trim() })}><Check aria-hidden="true" />Listo</Button>
            </div>
          ) : (
            <StationSearch charging={charging} value={value} choose={choose} manual={manual} options={options} failed={failed} />
          )}
        </div>
      )}
    </div>
  );
}
