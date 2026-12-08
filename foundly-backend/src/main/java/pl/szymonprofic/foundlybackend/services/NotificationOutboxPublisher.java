package pl.szymonprofic.foundlybackend.services;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "foundly.notifications.enabled", havingValue = "true")
public class NotificationOutboxPublisher {
    private static final Logger log = LoggerFactory.getLogger(NotificationOutboxPublisher.class);
    private static final String TOPIC = "notifications.email";

    private final JdbcTemplate jdbc;
    private final KafkaTemplate<String, String> kafka;
    private final Clock clock;

    @Scheduled(fixedDelayString = "${foundly.notifications.poll-interval}",
            initialDelayString = "${foundly.notifications.poll-interval}")
    public void poll() {
        for (int i = 0; i < 20; i++) {
            var next = claim();
            if (next.isEmpty() || !publish(next.get())) return;
        }
    }

    private Optional<ClaimedEvent> claim() {
        UUID token = UUID.randomUUID();
        Instant now = clock.instant();
        return jdbc.query("""
                WITH next_event AS (
                    SELECT event_id FROM outbox_events
                    WHERE published_at IS NULL AND available_at <= ?
                    ORDER BY available_at, created_at, event_id LIMIT 1 FOR UPDATE SKIP LOCKED
                )
                UPDATE outbox_events AS event
                SET claim_token = ?, available_at = ?, attempts = attempts + 1
                FROM next_event WHERE event.event_id = next_event.event_id
                RETURNING event.event_id, event.payload::text, event.attempts
                """, (row, index) -> new ClaimedEvent(row.getObject(1, UUID.class), row.getString(2),
                row.getInt(3), token), Timestamp.from(now), token, Timestamp.from(now.plusSeconds(60)))
                .stream().findFirst();
    }

    private boolean publish(ClaimedEvent event) {
        try {
            kafka.send(TOPIC, event.id().toString(), event.payload()).join();
        } catch (RuntimeException exception) {
            long delaySeconds = 1L << Math.min(event.attempts(), 8);
            jdbc.update("""
                    UPDATE outbox_events SET claim_token = NULL, available_at = ?
                    WHERE event_id = ? AND claim_token = ?
                    """, Timestamp.from(clock.instant().plusSeconds(delaySeconds)), event.id(), event.token());
            log.warn("Notification publish failed for event {}; attempt={}", event.id(), event.attempts());
            return false;
        }
        jdbc.update("""
                UPDATE outbox_events SET claim_token = NULL, published_at = ?
                WHERE event_id = ? AND claim_token = ?
                """, Timestamp.from(clock.instant()), event.id(), event.token());
        return true;
    }

    private record ClaimedEvent(UUID id, String payload, int attempts, UUID token) {}
}
