package com.fuelytics.backend.repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.SqlArrayValue;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.fuelytics.backend.entity.GasStation;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.json.JsonMapper;

@Repository
public class GasStationRepository {
    private static final JsonMapper JSON = JsonMapper.builder()
            .propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE).build();
    private static final int BATCH_SIZE = 500;
    private static final int MAX_MISSING_PERCENT = 10;
    private static final String UPSERT = """
            INSERT INTO gas_stations (external_id, name, address, postal_code, locality, municipality,
                municipality_id, province, province_id, region_id, latitude, longitude, schedule, margin,
                sale_type, prices, updated_at)
            SELECT external_id, name, address, postal_code, locality, municipality,
                municipality_id, province, province_id, region_id, latitude, longitude, schedule, margin,
                sale_type, prices, ?
            FROM jsonb_populate_recordset(NULL::gas_stations, ?::jsonb)
            ON CONFLICT (external_id) DO UPDATE SET
                name = excluded.name, address = excluded.address, postal_code = excluded.postal_code,
                locality = excluded.locality, municipality = excluded.municipality,
                municipality_id = excluded.municipality_id, province = excluded.province,
                province_id = excluded.province_id, region_id = excluded.region_id,
                latitude = excluded.latitude, longitude = excluded.longitude, schedule = excluded.schedule,
                margin = excluded.margin, sale_type = excluded.sale_type, prices = excluded.prices,
                active = TRUE, updated_at = excluded.updated_at
            """;

    public record Catalog(List<GasStation> stations, Instant modifiedAt) {
        public Catalog {
            stations = List.copyOf(stations);
        }
    }

    private final JdbcTemplate db;

    public GasStationRepository(JdbcTemplate db) {
        this.db = db;
    }

    public Catalog loadActive() {
        return db.query("""
                SELECT row_to_json(s) AS station, (SELECT max(updated_at) FROM gas_stations) AS modified_at
                FROM gas_stations s WHERE active
                """, rs -> {
            List<GasStation> stations = new ArrayList<>();
            Instant modifiedAt = null;
            while (rs.next()) {
                stations.add(JSON.readValue(rs.getString("station"), GasStation.class));
                modifiedAt = rs.getTimestamp("modified_at").toInstant();
            }
            return new Catalog(stations, modifiedAt);
        });
    }

    @Transactional
    public Catalog synchronize(Catalog previous, List<GasStation> incoming) {
        if (incoming.isEmpty()) {
            throw new IllegalArgumentException("El catálogo está vacío");
        }

        // Serialize imports across replicas without blocking readers or holding a lock during HTTP.
        db.execute("LOCK TABLE gas_stations IN SHARE ROW EXCLUSIVE MODE");
        Timestamp lastChange = db.queryForObject("SELECT max(updated_at) FROM gas_stations", Timestamp.class);
        if (lastChange == null || !lastChange.toInstant().equals(previous.modifiedAt())) {
            previous = loadActive();
        }

        var remaining = new HashMap<String, GasStation>();
        previous.stations().forEach(station -> remaining.put(station.externalId(), station));
        List<GasStation> changes = new ArrayList<>();
        for (GasStation station : incoming) {
            if (!station.equals(remaining.remove(station.externalId()))) {
                changes.add(station);
            }
        }
        // A valid JSON response may still be missing a whole region or use different IDs.
        if (remaining.size() * 100L > previous.stations().size() * (long) MAX_MISSING_PERCENT) {
            throw new IllegalArgumentException("El catálogo de gasolineras parece incompleto");
        }
        if (changes.isEmpty() && remaining.isEmpty()) {
            return previous;
        }

        Timestamp changeTime = db.queryForObject("SELECT clock_timestamp()", Timestamp.class);
        for (int i = 0; i < changes.size(); i += BATCH_SIZE) {
            var batch = changes.subList(i, Math.min(i + BATCH_SIZE, changes.size()));
            db.update(UPSERT, changeTime, JSON.writeValueAsString(batch));
        }
        if (!remaining.isEmpty()) {
            db.update("UPDATE gas_stations SET active = FALSE, updated_at = ? WHERE external_id = ANY (?)",
                    changeTime, new SqlArrayValue("text", remaining.keySet().toArray()));
        }
        return new Catalog(incoming, changeTime.toInstant());
    }
}
