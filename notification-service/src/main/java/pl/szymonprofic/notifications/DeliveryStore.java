package pl.szymonprofic.notifications;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.sqlite.SQLiteConfig;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Component
@ConditionalOnProperty(name = "foundly.email.send-enabled", havingValue = "true")
class DeliveryStore implements AutoCloseable {
    private final FileChannel lock;
    private final Connection sqlite;

    DeliveryStore(EmailProperties properties) throws IOException, SQLException {
        Path database = properties.database().toAbsolutePath().normalize();
        Files.createDirectories(database.getParent());
        lock = FileChannel.open(database.resolveSibling(database.getFileName() + ".lock"),
                StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        try {
            if (lock.tryLock() == null) throw new IllegalStateException("The delivery database is in use");
            SQLiteConfig config = new SQLiteConfig();
            config.setBusyTimeout(5000);
            config.setSynchronous(SQLiteConfig.SynchronousMode.FULL);
            config.setJournalMode(SQLiteConfig.JournalMode.WAL);
            sqlite = config.createConnection("jdbc:sqlite:" + database);
            try (var statement = sqlite.createStatement()) {
                statement.execute("""
                        CREATE TABLE IF NOT EXISTS email_delivery (
                            event_id TEXT PRIMARY KEY,
                            attempt INTEGER NOT NULL,
                            status TEXT NOT NULL,
                            retry_at INTEGER NOT NULL DEFAULT 0,
                            error TEXT,
                            updated_at INTEGER NOT NULL
                        )
                        """);
            } catch (SQLException exception) {
                sqlite.close();
                throw exception;
            }
        } catch (IOException | SQLException | RuntimeException exception) {
            lock.close();
            throw exception;
        }
    }

    synchronized Optional<State> find(UUID eventId) throws SQLException {
        try (var query = sqlite.prepareStatement("""
                SELECT attempt, status, retry_at, error FROM email_delivery WHERE event_id = ?
                """)) {
            query.setString(1, eventId.toString());
            try (var rows = query.executeQuery()) {
                if (!rows.next()) return Optional.empty();
                return Optional.of(new State(rows.getInt(1), DeliveryStatus.valueOf(rows.getString(2)),
                        Instant.ofEpochMilli(rows.getLong(3)), rows.getString(4)));
            }
        }
    }

    synchronized void claim(UUID eventId, int attempt, Instant now) throws SQLException {
        try (var update = sqlite.prepareStatement("""
                INSERT INTO email_delivery (event_id, attempt, status, updated_at)
                VALUES (?, ?, 'SENDING', ?)
                ON CONFLICT(event_id) DO UPDATE SET attempt = excluded.attempt, status = 'SENDING',
                    retry_at = 0, error = NULL, updated_at = excluded.updated_at
                WHERE email_delivery.status = 'RETRYABLE' AND email_delivery.attempt + 1 = excluded.attempt
                    AND email_delivery.retry_at <= excluded.updated_at
                """)) {
            update.setString(1, eventId.toString());
            update.setInt(2, attempt);
            update.setLong(3, now.toEpochMilli());
            if (update.executeUpdate() != 1) throw new IllegalStateException("Delivery claim changed");
        }
    }

    synchronized void finish(UUID eventId, State result, Instant now) throws SQLException {
        try (var update = sqlite.prepareStatement("""
                UPDATE email_delivery SET status = ?, retry_at = ?, error = ?, updated_at = ?
                WHERE event_id = ? AND attempt = ? AND status = 'SENDING'
                """)) {
            update.setString(1, result.status().name());
            update.setLong(2, result.retryAt().toEpochMilli());
            update.setString(3, result.error());
            update.setLong(4, now.toEpochMilli());
            update.setString(5, eventId.toString());
            update.setInt(6, result.attempt());
            if (update.executeUpdate() != 1) throw new IllegalStateException("Delivery claim changed");
        }
    }

    @Override
    public synchronized void close() throws SQLException, IOException {
        try {
            sqlite.close();
        } finally {
            lock.close();
        }
    }

    record State(int attempt, DeliveryStatus status, Instant retryAt, String error) {}
}
