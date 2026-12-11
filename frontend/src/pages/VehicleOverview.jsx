import useActionGuard from "../hooks/useActionGuard";
import { Link, useOutletContext, useNavigate } from "react-router-dom";
import { Pencil, Trash2 } from "lucide-react";
import { Button } from "../components/ui/button";
import { Surface } from "../components/ui/surface";
import { apiFetch } from "../services/api";
import { useState } from "react";
import { formatGearboxType, formatVehicleEnergyType, getConsumptionUnit, getQuantityUnit, getOdometerLabel, getOdometerUnit } from "../utils/vehicleLabels";

export default function VehicleOverview() {
  const { guard, isActive } = useActionGuard();
  const { selectedVehicle } = useOutletContext();
  const navigate = useNavigate();
  const [deleting, setDeleting] = useState(false);
  const [error, setError] = useState("");

  const vehicleInfo = [
    { label: "Combustible", value: formatVehicleEnergyType(selectedVehicle.vehicleEnergyType) },
    { label: "Marca", value: selectedVehicle.brand || "---" },
    { label: "Modelo", value: selectedVehicle.model || "---" },
    { label: "Año", value: selectedVehicle.year || "---" },
    { label: "Potencia", value: selectedVehicle.power ? `${selectedVehicle.power} CV` : "---" },
    ...(selectedVehicle.vehicleEnergyType !== "electric"
      ? [{ label: "Cilindrada", value: selectedVehicle.cc ? `${selectedVehicle.cc} cc` : "---" }]
      : []),
    { label: "Cambio", value: formatGearboxType(selectedVehicle.gearbox) },
    { label: selectedVehicle.vehicleEnergyType === "electric" ? "Capacidad batería" : "Capacidad depósito", value: selectedVehicle.tankCapacity != null ? `${selectedVehicle.tankCapacity} ${getQuantityUnit(selectedVehicle.vehicleEnergyType)}` : "---" },
    { label: "Consumo oficial", value: selectedVehicle.officialConsumption ? `${selectedVehicle.officialConsumption} ${getConsumptionUnit(selectedVehicle.vehicleType, selectedVehicle.vehicleEnergyType)}` : "---" },
    { label: getOdometerLabel(selectedVehicle.vehicleType), value: selectedVehicle.odometer != null ? `${selectedVehicle.odometer.toLocaleString("es-ES")} ${getOdometerUnit(selectedVehicle.vehicleType)}` : "---" },
  ];

  return (
    <section className="w-full">
      <Surface as="article" className="fl-workspace">
        <div className="mb-6 flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
          <div><p className="fl-eyebrow">Resumen</p><h2 className="fl-section-title mt-2">La ficha de tu vehículo</h2></div>
          <div className="flex w-full items-center gap-3 sm:ml-auto sm:w-auto">
            <Button asChild variant="outline" className="flex-1 sm:flex-none focus-visible:transition-none"><Link to={`/vehicles/${selectedVehicle.id}/edit`}><Pencil aria-hidden="true" />Editar</Link></Button>
            <Button
              type="button"
              onClick={guard(async () => {
                const confirmed = window.confirm("¿Seguro que quieres eliminar este coche? Esta acción no se puede deshacer.");

                if (!confirmed) return;

                setDeleting(true);
                setError("");

                try {
                  const resp = await apiFetch(`/api/vehicles/${selectedVehicle.id}`, {
                    method: "DELETE",
                  });

                  if (!resp.ok) {
                    const err = await resp.json().catch(() => ({}));
                    throw new Error(err.message || "Error eliminando el vehículo");
                  }

                  if (!isActive()) return;
                  navigate("/dashboard");
                } catch (e) {
                  if (!isActive()) return;
                  setError(e.message || "Error eliminando el vehículo");
                } finally {
                  setDeleting(false);
                }
              })}
              pending={deleting} pendingLabel="Eliminando..." disabled={deleting}
              variant="destructive" className="flex-1 sm:flex-none focus-visible:transition-none"
            >
              <Trash2 aria-hidden="true" />Borrar
            </Button>
          </div>
        </div>
        {error ? (
          <div role="alert" className="fl-feedback-error">{error}</div>
        ) : null}

        <div className="fl-vehicle-facts">
          {[
            { title: "Identificación", items: vehicleInfo.slice(0, 4) },
            { title: "Motor y transmisión", items: vehicleInfo.slice(4, 7) },
            { title: "Uso y consumo", items: vehicleInfo.slice(7) },
          ].map(({ title, items }) => (
            <section key={title}>
              <h3 className="fl-facts-heading">{title}</h3>
              <dl>{items.map(({ label, value }) => (
                <div key={label} className="fl-fact-row"><dt>{label}</dt><dd>{value}</dd></div>
              ))}</dl>
            </section>
          ))}
        </div>
      </Surface>
    </section>
  );
}
