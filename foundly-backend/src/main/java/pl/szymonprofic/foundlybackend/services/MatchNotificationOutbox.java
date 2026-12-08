package pl.szymonprofic.foundlybackend.services;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import pl.szymonprofic.foundlybackend.services.MatchingRankingService.RankedMatch;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

@Service
public class MatchNotificationOutbox {
    private final JdbcTemplate jdbc;
    private final boolean enabled;
    private final double minimumScore;

    public MatchNotificationOutbox(JdbcTemplate jdbc, @Value("${foundly.notifications.enabled}") boolean enabled,
                                   @Value("${foundly.notifications.min-score}") double minimumScore) {
        if (!Double.isFinite(minimumScore) || minimumScore < 0 || minimumScore > 1) {
            throw new IllegalArgumentException("Notification score must be between 0 and 1");
        }
        this.jdbc = jdbc;
        this.enabled = enabled;
        this.minimumScore = minimumScore;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueue(UUID matchId, RankedMatch match, Instant now) {
        if (!enabled || match.scores().finalScore() < minimumScore) return;
        jdbc.update("""
                WITH recipients AS MATERIALIZED (
                    SELECT gen_random_uuid() AS event_id, report.id AS report_id,
                           CASE WHEN report.id = ? THEN ? ELSE ? END AS matched_report_id,
                           author.id AS user_id, author.email
                    FROM report JOIN app_user author ON author.id = report.author_id
                    WHERE report.id IN (?, ?) AND author.email_verified AND btrim(author.email) <> ''
                )
                INSERT INTO outbox_events
                    (event_id, match_id, recipient_user_id, event_type, payload, created_at, available_at)
                SELECT event_id, ?, user_id, 'REPORT_MATCH_FOUND',
                       jsonb_build_object('eventId', event_id, 'version', 1, 'type', 'REPORT_MATCH_FOUND',
                                          'occurredAt', CAST(? AS text), 'matchId', CAST(? AS uuid),
                                          'recipientEmail', email, 'reportId', report_id,
                                          'matchedReportId', matched_report_id),
                       ?, ?
                FROM recipients
                ON CONFLICT (match_id, recipient_user_id, event_type) DO NOTHING
                """, match.lostReportId(), match.foundReportId(), match.lostReportId(),
                match.lostReportId(), match.foundReportId(), matchId, now.toString(), matchId,
                Timestamp.from(now), Timestamp.from(now));
    }
}
