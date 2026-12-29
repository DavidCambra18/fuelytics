import { ChevronDown, Clock3, Droplets, Gauge } from "lucide-react";
import { formatDrivingTime } from "../utils/statistics";
import { getConsumptionUnitForFuel } from "../utils/vehicleLabels";
import { Field, Input } from "./ui/field";

function Reading({ icon: Icon, label, children }) {
  return (
    <div title={label}>
      <dt><Icon size={16} aria-hidden="true" /><span className="sr-only">{label}</span></dt>
      <dd>{children}</dd>
    </div>
  );
}

export function DrivingReadings({ fueling, vehicleType }) {
  const { distance, drivingMinutes, averageSpeed, boardConsumption, fuelType } = fueling;
  const timed = vehicleType !== "agricultural" && drivingMinutes > 0;
  const speed = averageSpeed ?? (timed && distance > 0 ? distance * 60 / drivingMinutes : null);
  if (!timed && speed == null && boardConsumption == null) return null;

  return (
    <dl className="fl-driving-readings" aria-label="Datos de conducción">
      {timed && (
        <Reading icon={Clock3} label="Tiempo de conducción">{formatDrivingTime(drivingMinutes)}</Reading>
      )}
      {speed != null && (
        <Reading icon={Gauge} label={averageSpeed == null ? "Velocidad media calculada" : "Velocidad media de a bordo"}>
          {speed.toLocaleString("es-ES", { maximumFractionDigits: 1 })} km/h
        </Reading>
      )}
      {boardConsumption != null && (
        <Reading icon={Droplets} label="Consumo medio de a bordo">
          {boardConsumption.toLocaleString("es-ES", { maximumFractionDigits: 2 })} {getConsumptionUnitForFuel(vehicleType, fuelType)}
        </Reading>
      )}
    </dl>
  );
}

export function OnboardFields({ vehicleType, initial, data, fieldProps, onChange }) {
  const timed = vehicleType !== "agricultural";
  const hasReadings = (timed && initial?.drivingMinutes > 0) || initial?.averageSpeed != null || initial?.boardConsumption != null;
  const duration = fieldProps("drivingMinutes");
  const speed = fieldProps("averageSpeed");
  const consumption = fieldProps("boardConsumption");
  const unit = getConsumptionUnitForFuel(vehicleType, data.fuelType);
  const hasError = [duration, speed, consumption].some(field => field["aria-invalid"]);

  return (
    <details className="fl-onboard" open={hasReadings || hasError}
      onInvalid={event => { event.currentTarget.open = true; }}>
      <summary className="fl-label">
        <ChevronDown size={16} aria-hidden="true" />
        <span>Datos del ordenador de a bordo</span>
        <span className="text-xs text-muted-foreground">Opcional</span>
      </summary>
      <p className="fl-supporting">
        {data.fuelType === "electricity" ? "Desde la última recarga." : "Desde el último repostaje."}
      </p>
      <div className={timed ? "fl-onboard-fields" : "fl-form-grid"}>
        {timed && (
          <div className="fl-field-group">
            <label id="fueling-duration-label" className="fl-label" htmlFor={duration.id}>Tiempo de conducción</label>
            <div className="fl-field fl-duration" role="group" aria-labelledby="fueling-duration-label"
              aria-invalid={duration["aria-invalid"]}>
              <label>
                <input type="number" inputMode="numeric" min="0" max="9999" step="1" placeholder="00"
                  {...duration} name="tripHours" aria-label="Horas" value={data.tripHours} onChange={onChange} />
                <span aria-hidden="true">h</span>
              </label>
              <label>
                <input type="number" inputMode="numeric" min="0" max="59" step="1" placeholder="00"
                  aria-invalid={duration["aria-invalid"]} aria-describedby={duration["aria-describedby"]}
                  name="tripMinutes" aria-label="Minutos" value={data.tripMinutes} onChange={onChange} />
                <span aria-hidden="true">min</span>
              </label>
            </div>
          </div>
        )}
        <Field id={speed.id} label={<>Velocidad media<span className="sr-only"> (km/h)</span></>}>
          <div className="fl-onboard-value">
            <Input type="number" inputMode="numeric" min="0" max="500" step="1" placeholder="0"
              {...speed} name="averageSpeed" value={data.averageSpeed} onChange={onChange} />
            <span aria-hidden="true">km/h</span>
          </div>
        </Field>
        <Field id={consumption.id} label={<>Consumo medio<span className="sr-only"> ({unit})</span></>}>
          <div className="fl-onboard-value">
            <Input type="number" inputMode="decimal" min="0" max="999.99" step="0.01" placeholder="0,0"
              {...consumption} name="boardConsumption" value={data.boardConsumption} onChange={onChange} />
            <span aria-hidden="true">{unit}</span>
          </div>
        </Field>
      </div>
    </details>
  );
}
