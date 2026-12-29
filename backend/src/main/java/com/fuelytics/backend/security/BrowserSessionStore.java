package com.fuelytics.backend.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BrowserSessionStore {
    public record Session(Integer userId, String username, String email, long expiresAt) {}
    private record Stored(Integer userId, String username, String email, Instant lastSeen, Instant expires) {}

    private static final Pattern SESSION_ID = Pattern.compile("[A-Za-z0-9_-]{43}");
    private final SecureRandom random = new SecureRandom();
    private final JdbcTemplate db;
    private final Duration lifetime;
    private final Duration idle;
    private final Clock clock;

    @Autowired
    public BrowserSessionStore(JdbcTemplate db,
            @Value("${app.browser-session.max-days}") int maxDays,
            @Value("${app.browser-session.idle-days}") int idleDays) {
        this(db, maxDays, idleDays, Clock.systemUTC());
    }

    BrowserSessionStore(JdbcTemplate db, int maxDays, int idleDays, Clock clock) {
        if (maxDays < 1 || idleDays < 1) throw new IllegalArgumentException("La sesión debe durar al menos un día");
        this.db = db;
        this.lifetime = Duration.ofDays(maxDays);
        this.idle = Duration.ofDays(idleDays);
        this.clock = clock;
    }

    public long cookieSeconds() {
        return lifetime.toSeconds();
    }

    @Transactional
    public String issue(Integer userId, String previous) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant now = clock.instant();
        revoke(previous);
        db.update("""
                INSERT INTO browser_sessions (token_hash, user_id, last_seen_at, expires_at)
                VALUES (?, ?, ?, ?)
                """, hash(token), userId, Timestamp.from(now), Timestamp.from(now.plus(lifetime)));
        return token;
    }

    public Session find(String token, boolean recordActivity) {
        if (!validFormat(token)) return null;
        byte[] key = hash(token);
        Instant now = clock.instant();
        var matches = db.query("""
                SELECT s.user_id, u.username, u.email, s.last_seen_at, s.expires_at
                  FROM browser_sessions s JOIN users u ON u.id = s.user_id
                 WHERE s.token_hash = ? AND s.expires_at > ? AND s.last_seen_at > ?
                """, (rs, row) -> new Stored(rs.getInt("user_id"), rs.getString("username"),
                        rs.getString("email"), rs.getTimestamp("last_seen_at").toInstant(),
                        rs.getTimestamp("expires_at").toInstant()),
                key, Timestamp.from(now), Timestamp.from(now.minus(idle)));
        if (matches.isEmpty()) return null;
        Stored stored = matches.get(0);
        Instant lastSeen = stored.lastSeen();
        // A page can issue many requests together. Persist activity at most once per minute.
        if (recordActivity && !lastSeen.plusSeconds(60).isAfter(now)) {
            db.update("UPDATE browser_sessions SET last_seen_at = ? WHERE token_hash = ? AND last_seen_at <= ?",
                    Timestamp.from(now), key, Timestamp.from(now.minusSeconds(60)));
            lastSeen = now;
        }
        long deadline = Math.min(stored.expires().toEpochMilli(), lastSeen.plus(idle).toEpochMilli());
        return new Session(stored.userId(), stored.username(), stored.email(), deadline);
    }

    public void revoke(String token) {
        if (validFormat(token)) db.update("DELETE FROM browser_sessions WHERE token_hash = ?", hash(token));
    }

    @Scheduled(initialDelay = 1, fixedDelay = 6, timeUnit = TimeUnit.HOURS)
    public void removeExpired() {
        Instant now = clock.instant();
        db.update("DELETE FROM browser_sessions WHERE expires_at <= ? OR last_seen_at <= ?",
                Timestamp.from(now), Timestamp.from(now.minus(idle)));
    }

    private static boolean validFormat(String token) {
        return token != null && SESSION_ID.matcher(token).matches();
    }

    private static byte[] hash(String token) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
