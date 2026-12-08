package pl.szymonprofic.notifications;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import pl.szymonprofic.notifications.DeliveryStore.State;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

@Component
class EmailListener {
    static final String TOPIC = "notifications.email";
    static final String RETRY_TOPIC = TOPIC + ".retry";
    static final String DLQ_TOPIC = TOPIC + ".dlq";
    private static final String ATTEMPT_HEADER = "foundly-email-attempt";
    private static final String ERROR_HEADER = "foundly-email-error";
    private static final String GROUP = "foundly-email";
    private static final Logger log = LoggerFactory.getLogger(EmailListener.class);

    private final KafkaTemplate<String, String> kafka;
    private final EmailProperties properties;
    private final MatchEmailTemplate template;
    private final Optional<DeliveryStore> store;
    private final Optional<SmtpDelivery> smtp;
    private final Clock clock;

    EmailListener(KafkaTemplate<String, String> kafka, EmailProperties properties, MatchEmailTemplate template,
                  Optional<DeliveryStore> store, Optional<SmtpDelivery> smtp, Clock clock) {
        this.kafka = kafka;
        this.properties = properties;
        this.template = template;
        this.store = store;
        this.smtp = smtp;
        this.clock = clock;
    }

    @KafkaListener(topics = TOPIC, groupId = GROUP, autoStartup = "${foundly.email.send-enabled}")
    void receive(ConsumerRecord<String, String> record) throws SQLException {
        handle(record, 1);
    }

    @KafkaListener(topics = RETRY_TOPIC, groupId = GROUP, autoStartup = "${foundly.email.send-enabled}")
    void receiveRetry(ConsumerRecord<String, String> record) throws SQLException {
        Header header = record.headers().lastHeader(ATTEMPT_HEADER);
        int attempt = header != null && header.value() != null && header.value().length == Integer.BYTES
                ? ByteBuffer.wrap(header.value()).getInt() : 0;
        if (attempt < 2 || attempt > 10) {
            forward(record, DLQ_TOPIC, attempt, "INVALID_RETRY_ATTEMPT");
            return;
        }
        handle(record, attempt);
    }

    @KafkaListener(topics = TOPIC, groupId = GROUP + "-preview",
            autoStartup = "#{!${foundly.email.send-enabled}}")
    void preview(ConsumerRecord<String, String> record) {
        try {
            var event = EmailEvent.parse(record.key(), record.value());
            template.render(event);
            log.info("Rendered notification preview for event {}", event.eventId());
        } catch (IllegalArgumentException exception) {
            log.warn("Invalid notification preview at partition {}, offset {}", record.partition(), record.offset());
        }
    }

    private void handle(ConsumerRecord<String, String> record, int attempt) throws SQLException {
        EmailEvent event;
        try {
            event = EmailEvent.parse(record.key(), record.value());
        } catch (IllegalArgumentException exception) {
            forward(record, DLQ_TOPIC, attempt, exception.getMessage());
            return;
        }
        var deliveries = store.orElseThrow();
        var previous = deliveries.find(event.eventId());
        if (previous.isPresent()) {
            var state = previous.get();
            if (state.status() == DeliveryStatus.ACCEPTED || attempt < state.attempt()) return;
            if (attempt == state.attempt()) {
                if (state.status() == DeliveryStatus.SENDING) {
                    // This attempt has no result. It may have already been accepted by SMTP.
                    state = save(deliveries, event, attempt, DeliveryStatus.UNKNOWN, "INTERRUPTED_SMTP_ATTEMPT");
                }
                route(record, state);
                return;
            }
            if (state.status() != DeliveryStatus.RETRYABLE || attempt != state.attempt() + 1) {
                forward(record, DLQ_TOPIC, attempt, "UNEXPECTED_RETRY_ATTEMPT");
                return;
            }
            if (clock.instant().isBefore(state.retryAt())) {
                throw new IllegalStateException("Email retry is waiting for its scheduled time");
            }
        } else if (attempt != 1) {
            forward(record, DLQ_TOPIC, attempt, "MISSING_DELIVERY_ATTEMPT");
            return;
        }

        var message = template.render(event);
        deliveries.claim(event.eventId(), attempt, clock.instant());
        var result = smtp.orElseThrow().send(event, message);
        route(record, save(deliveries, event, attempt, result.status(), result.error()));
    }

    private State save(DeliveryStore deliveries, EmailEvent event, int attempt, DeliveryStatus status, String error)
            throws SQLException {
        Instant now = clock.instant();
        Instant retryAt = Instant.EPOCH;
        if (status == DeliveryStatus.RETRYABLE) {
            if (attempt >= properties.maxAttempts()) {
                status = DeliveryStatus.FAILED;
                error = "RETRY_EXHAUSTED_" + error;
            } else {
                long delay = Math.min(60, properties.retryDelaySeconds() * (1L << (attempt - 1)));
                retryAt = now.plusSeconds(delay);
            }
        }
        var result = new State(attempt, status, retryAt, error);
        deliveries.finish(event.eventId(), result, now);
        log.info("Email event {} attempt {} finished with {}", event.eventId(), attempt, status);
        return result;
    }

    private void route(ConsumerRecord<String, String> record, State state) {
        switch (state.status()) {
            case RETRYABLE -> forward(record, RETRY_TOPIC, state.attempt() + 1, state.error());
            case FAILED, UNKNOWN -> forward(record, DLQ_TOPIC, state.attempt(), state.error());
            case ACCEPTED -> { }
            case SENDING -> throw new IllegalStateException("Email attempt has no result");
        }
    }

    private void forward(ConsumerRecord<String, String> source, String topic, int attempt, String error) {
        var target = new ProducerRecord<>(topic, source.key(), source.value());
        target.headers().add(ATTEMPT_HEADER, ByteBuffer.allocate(Integer.BYTES).putInt(attempt).array());
        target.headers().add(ERROR_HEADER, error.getBytes(StandardCharsets.UTF_8));
        kafka.send(target).join();
        if (topic.equals(DLQ_TOPIC)) {
            log.warn("Email event from {} partition {} offset {} sent to DLQ with reason {}",
                    source.topic(), source.partition(), source.offset(), error);
        }
    }
}
