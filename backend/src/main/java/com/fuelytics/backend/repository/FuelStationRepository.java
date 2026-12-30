package com.fuelytics.backend.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.SqlArrayValue;
import org.springframework.stereotype.Repository;

import com.fuelytics.backend.entity.FuelStation;

@Repository
public class FuelStationRepository {
    public record Match(FuelStation station, Double distanceKm, String margin) {}

    private final JdbcTemplate db;

    public FuelStationRepository(JdbcTemplate db) {
        this.db = db;
    }

    private static FuelStation catalogStation(ResultSet rs) throws SQLException {
        return FuelStation.fromCatalog(rs.getLong("id"), rs.getString("name"),
                rs.getString("address"), rs.getString("municipality"));
    }

    public Optional<FuelStation> findActive(long id) {
        return db.query("""
                SELECT id, name, address, municipality FROM gas_stations WHERE active AND id = ?
                """, (rs, row) -> catalogStation(rs), id).stream().findFirst();
    }

    public List<Match> search(String text, String[] terms) {
        return db.query("""
                SELECT id, name, address, municipality, margin
                FROM gas_stations
                WHERE active AND translate(lower(concat_ws(' ', name, municipality, locality, address,
                        postal_code, province)), 'áéíóúüñçàèìòù', 'aeiouuncaeiou') LIKE ALL (?)
                ORDER BY (strpos(?, ' ' || translate(lower(municipality),
                        'áéíóúüñçàèìòù', 'aeiouuncaeiou') || ' ') > 0) DESC,
                        name, municipality, address, id LIMIT 20
                """, (rs, row) -> new Match(catalogStation(rs), null, rs.getString("margin")),
                new SqlArrayValue("text", (Object[]) terms), " " + text + " ");
    }

    public List<Match> nearby(double latitude, double longitude) {
        return db.query("""
                SELECT * FROM (
                    SELECT id, name, address, municipality, margin,
                        6371 * acos(least(1.0, greatest(-1.0,
                            sin(radians(?)) * sin(radians(latitude)) +
                            cos(radians(?)) * cos(radians(latitude)) * cos(radians(longitude - ?))
                        ))) AS distance_km
                    FROM gas_stations
                    WHERE active AND latitude BETWEEN ? AND ? AND longitude IS NOT NULL
                ) nearby
                WHERE distance_km <= 25
                ORDER BY distance_km, id LIMIT 20
                """, (rs, row) -> new Match(catalogStation(rs), rs.getDouble("distance_km"), rs.getString("margin")),
                latitude, latitude, longitude, latitude - 0.23, latitude + 0.23);
    }

    public List<FuelStation> recent(String email, boolean charging) {
        return db.query("""
                WITH recent AS (
                    SELECT DISTINCT ON (f.gas_station_id,
                            CASE WHEN f.gas_station_id IS NULL THEN lower(f.station_name) END,
                            CASE WHEN f.gas_station_id IS NULL THEN f.station_brand END)
                        f.date, f.id AS entry_id, f.station_name, f.station_brand,
                        s.id, s.name, s.address, s.municipality
                    FROM fuel_entries f
                    JOIN vehicles v ON v.id = f.vehicle_id
                    JOIN users u ON u.id = v.user_id
                    LEFT JOIN gas_stations s ON s.id = f.gas_station_id
                    WHERE u.email = ? AND (f.fuel_type = 'electricity') = ?
                        AND f.station_name IS NOT NULL AND (s.active OR f.gas_station_id IS NULL)
                    ORDER BY f.gas_station_id,
                        CASE WHEN f.gas_station_id IS NULL THEN lower(f.station_name) END,
                        CASE WHEN f.gas_station_id IS NULL THEN f.station_brand END,
                        f.date DESC, f.id DESC
                )
                SELECT * FROM recent ORDER BY date DESC, entry_id DESC LIMIT 5
                """, (rs, row) -> rs.getObject("id") != null ? catalogStation(rs)
                        : new FuelStation(null, rs.getString("station_name"), null, null, rs.getString("station_brand")),
                email, charging);
    }
}
