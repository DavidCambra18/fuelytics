package com.fuelytics.backend.security;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

class BrowserSessionStoreTest {
    private final Instant login = Instant.parse("2026-01-01T10:00:00Z");
    private final Clock clock = mock(Clock.class);
    private final DriverManagerDataSource source = new DriverManagerDataSource(
            "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", "");
    private final JdbcTemplate db = new JdbcTemplate(source);
    private final BrowserSessionStore sessions = new BrowserSessionStore(db, 30, 14, clock);

    @BeforeEach void setup() {
        when(clock.instant()).thenReturn(login);
        db.execute("CREATE TABLE users (id INT PRIMARY KEY, username VARCHAR, email VARCHAR)");
        db.update("INSERT INTO users VALUES (7, 'alice', 'alice@example.com')");
        var migration = new ResourceDatabasePopulator(new FileSystemResource(
                Path.of("..", "database", "migrations", "2026-12-29-browser-sessions.sql")));
        migration.execute(source);
        migration.execute(source);
    }

    @AfterEach void close() {
        db.execute("SHUTDOWN");
    }

    @Test void activeSessionSurvivesRestartButCannotPassItsAbsoluteDeadline() {
        String id = sessions.issue(7, null);
        assertEquals(2_592_000, sessions.cookieSeconds());
        assertEquals(32, db.queryForObject("SELECT token_hash FROM browser_sessions", byte[].class).length);
        var restarted = new BrowserSessionStore(db, 30, 14, clock);
        when(clock.instant()).thenReturn(login.plus(12, ChronoUnit.DAYS));
        assertEquals(login.plus(26, ChronoUnit.DAYS).toEpochMilli(), restarted.find(id, true).expiresAt());
        when(clock.instant()).thenReturn(login.plus(24, ChronoUnit.DAYS));
        assertEquals(login.plus(30, ChronoUnit.DAYS).toEpochMilli(), restarted.find(id, true).expiresAt());
        when(clock.instant()).thenReturn(login.plus(30, ChronoUnit.DAYS));
        assertNull(restarted.find(id, true));
        restarted.removeExpired();
        assertEquals(0, db.queryForObject("SELECT count(*) FROM browser_sessions", Integer.class));
    }

    @Test void checkingDoesNotExtendIdleTimeOrReviveExpiredSessions() {
        String id = sessions.issue(7, null);
        when(clock.instant()).thenReturn(login.plus(13, ChronoUnit.DAYS));
        assertEquals(login.plus(14, ChronoUnit.DAYS).toEpochMilli(), sessions.find(id, false).expiresAt());
        when(clock.instant()).thenReturn(login.plus(14, ChronoUnit.DAYS));
        assertNull(sessions.find(id, true));
        sessions.removeExpired();
        assertEquals(0, db.queryForObject("SELECT count(*) FROM browser_sessions", Integer.class));
    }

    @Test void eachBrowserCanLogOutSeparatelyAndAccountDeletionInvalidatesAll() {
        String first = sessions.issue(7, null);
        String second = sessions.issue(7, null);
        String replacement = sessions.issue(7, first);
        assertNotEquals(first, second);
        assertNull(sessions.find(first, true));
        sessions.revoke(second);
        assertNull(sessions.find(second, true));
        assertEquals("alice", sessions.find(replacement, true).username());
        db.update("DELETE FROM users WHERE id = 7");
        assertNull(sessions.find(replacement, true));
        assertEquals(0, db.queryForObject("SELECT count(*) FROM browser_sessions", Integer.class));
    }
}
