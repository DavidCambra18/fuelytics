ALTER TABLE vehicles
  ADD COLUMN IF NOT EXISTS show_station_brand BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE fuel_entries
  ADD COLUMN IF NOT EXISTS gas_station_id BIGINT REFERENCES gas_stations(id),
  ADD COLUMN IF NOT EXISTS station_name TEXT,
  ADD COLUMN IF NOT EXISTS station_address TEXT,
  ADD COLUMN IF NOT EXISTS station_municipality TEXT,
  ADD COLUMN IF NOT EXISTS station_brand VARCHAR(60);

CREATE INDEX IF NOT EXISTS idx_fuel_entries_gas_station ON fuel_entries (gas_station_id) WHERE gas_station_id IS NOT NULL;
