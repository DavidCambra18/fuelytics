export function stationAddress(station) {
  return [station.address, station.municipality].filter(Boolean).join(" · ");
}

export function stationInput(station) {
  if (!station) return null;
  if (station.id != null) return { id: station.id };
  return { name: station.name.trim(), brand: station.brand || null };
}

export function stationAfterFuelChange(station, before, after) {
  return (before === "electricity") === (after === "electricity") ? station : null;
}
