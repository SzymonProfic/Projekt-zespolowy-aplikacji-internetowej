package pl.szymonprofic.notifications;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMultipart;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.eclipse.angus.mail.smtp.SMTPAddressFailedException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmailListenerTests {
    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");
    @TempDir Path temp;
    @Mock KafkaTemplate<String, String> kafka;
    @Mock SmtpDelivery smtp;
    @Mock Clock clock;
    @Captor ArgumentCaptor<ProducerRecord<String, String>> handoff;
    private EmailProperties properties;
    private MatchEmailTemplate template;
    private final UUID eventId = UUID.randomUUID();
    private final UUID reportId = UUID.randomUUID();
    private final UUID matchId = UUID.randomUUID();
    private final UUID matchedReportId = UUID.randomUUID();

    @BeforeEach
    void configure() throws Exception {
        properties = new EmailProperties(true, temp.resolve("delivery.sqlite"), "sender@example.test",
                URI.create("https://foundly.example"), 3, 5);
        template = new MatchEmailTemplate(properties);
    }

    @Test
    void acceptedDeliverySurvivesRestartAndIsNotSentAgain() throws Exception {
        when(clock.instant()).thenReturn(NOW);
        when(smtp.send(any(), argThat(message -> message.html().contains("report=" + reportId)
                && message.plainText().contains("report=" + reportId))))
                .thenReturn(new SmtpDelivery.Result(DeliveryStatus.ACCEPTED, null));
        try (var store = new DeliveryStore(properties)) {
            listener(store).receive(event());
        }
        try (var store = new DeliveryStore(properties)) {
            listener(store).receive(event());
            assertThat(store.find(eventId).orElseThrow().status()).isEqualTo(DeliveryStatus.ACCEPTED);
        }
        verify(smtp, times(1)).send(any(), any());
        verifyNoInteractions(kafka);
    }

    @Test
    void resendsTheRetryRecordAfterAFailedHandoffAndClaimsTheNextAttemptOnlyWhenDue() throws Exception {
        when(clock.instant()).thenReturn(NOW);
        when(smtp.send(any(), any()))
                .thenReturn(new SmtpDelivery.Result(DeliveryStatus.RETRYABLE, "SMTP_451"))
                .thenReturn(new SmtpDelivery.Result(DeliveryStatus.ACCEPTED, null));
        when(kafka.send(ArgumentMatchers.<ProducerRecord<String, String>>any()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("Kafka unavailable")))
                .thenReturn(brokerAck());
        try (var store = new DeliveryStore(properties)) {
            var listener = listener(store);
            assertThatThrownBy(() -> listener.receive(event())).hasCauseInstanceOf(IllegalStateException.class);
            listener.receive(event());
            verify(kafka, times(2)).send(handoff.capture());
            var sent = handoff.getValue();
            assertThat(sent.topic()).isEqualTo(EmailListener.RETRY_TOPIC);
            var retry = new ConsumerRecord<>(sent.topic(), 0, 0, sent.key(), sent.value());
            sent.headers().forEach(retry.headers()::add);
            assertThatThrownBy(() -> listener.receiveRetry(retry)).isInstanceOf(IllegalStateException.class);
            when(clock.instant()).thenReturn(NOW.plusSeconds(5));
            listener.receiveRetry(retry);
            listener.receiveRetry(retry);
            var state = store.find(eventId).orElseThrow();
            assertThat(state.status()).isEqualTo(DeliveryStatus.ACCEPTED);
            assertThat(state.attempt()).isEqualTo(2);
        }
        verify(smtp, times(2)).send(any(), any());
    }

    @Test
    void interruptedAttemptGoesToDlqWithoutResending() throws Exception {
        when(clock.instant()).thenReturn(NOW);
        when(kafka.send(ArgumentMatchers.<ProducerRecord<String, String>>any())).thenReturn(brokerAck());
        try (var store = new DeliveryStore(properties)) {
            store.claim(eventId, 1, NOW);
        }
        try (var store = new DeliveryStore(properties)) {
            listener(store).receive(event());
            assertThat(store.find(eventId).orElseThrow().status()).isEqualTo(DeliveryStatus.UNKNOWN);
        }
        verify(kafka).send(handoff.capture());
        assertThat(handoff.getValue().topic()).isEqualTo(EmailListener.DLQ_TOPIC);
        verifyNoInteractions(smtp);
    }

    @Test
    void malformedJsonAndMultipleRecipientsGoToDlqBeforeClaim() throws Exception {
        when(kafka.send(ArgumentMatchers.<ProducerRecord<String, String>>any())).thenReturn(brokerAck());
        try (var store = new DeliveryStore(properties)) {
            var listener = listener(store);
            listener.receive(new ConsumerRecord<>(EmailListener.TOPIC, 0, 0, eventId.toString(), "{"));
            listener.receive(new ConsumerRecord<>(EmailListener.TOPIC, 0, 1, eventId.toString(),
                    event().value().replace("alice@example.test", "alice@example.test, bob@example.test")));
            assertThat(store.find(eventId)).isEmpty();
        }
        verify(kafka, times(2)).send(handoff.capture());
        assertThat(handoff.getAllValues()).allSatisfy(sent -> assertThat(sent.topic()).isEqualTo(EmailListener.DLQ_TOPIC));
        assertThat(new String(handoff.getValue().headers().lastHeader("foundly-email-error").value(),
                StandardCharsets.UTF_8)).isEqualTo("INVALID_RECIPIENT");
        verifyNoInteractions(smtp);
    }

    @Test
    void eventVersionIsAnInteger() {
        var source = event();
        assertThatThrownBy(() -> EmailEvent.parse(source.key(),
                source.value().replace("\"version\":1", "\"version\":1.5")))
                .hasMessage("INVALID_JSON");
    }

    @Test
    void distinguishesSmtpRejectionsFromAnUnknownSendResult() throws Exception {
        var address = new InternetAddress("alice@example.test");
        var retry = new SMTPAddressFailedException(address, "RCPT TO", 451, "Try again later");
        var rejection = new SMTPAddressFailedException(address, "RCPT TO", 550, "Mailbox unavailable");
        assertThat(SmtpDelivery.classify(new MessagingException("SMTP error", retry), true).status())
                .isEqualTo(DeliveryStatus.RETRYABLE);
        assertThat(SmtpDelivery.classify(rejection, true).status()).isEqualTo(DeliveryStatus.FAILED);
        assertThat(SmtpDelivery.classify(new MessagingException("Connection lost"), true).status())
                .isEqualTo(DeliveryStatus.UNKNOWN);
    }

    @Test
    void sendsPlainTextAndHtmlAlternativesWithTheSameReportLink() throws Exception {
        var source = event();
        var parsed = EmailEvent.parse(source.key(), source.value());
        var sender = new SmtpDelivery(new JavaMailSenderImpl(), properties);
        var message = sender.createMessage(parsed, template.render(parsed));
        String link = "https://foundly.example/moje-ogloszenia/dopasowania?report=" + reportId;

        assertThat(message.getSubject()).isEqualTo("Foundly – nowe dopasowanie ogłoszenia");
        assertThat(message.isMimeType("multipart/alternative")).isTrue();
        var parts = (MimeMultipart) message.getContent();
        assertThat(parts.getCount()).isEqualTo(2);
        assertThat(parts.getBodyPart(0).isMimeType("text/plain")).isTrue();
        assertThat(parts.getBodyPart(0).getContent().toString()).contains(link);
        assertThat(parts.getBodyPart(1).isMimeType("text/html")).isTrue();
        assertThat(parts.getBodyPart(1).getContent().toString())
                .contains("href=\"" + link + "\"", "Zobacz dopasowania", "foundly<span")
                .doesNotContain("{{matchesUrl}}");
    }

    private EmailListener listener(DeliveryStore store) {
        return new EmailListener(kafka, properties, template, Optional.of(store), Optional.of(smtp), clock);
    }

    private CompletableFuture<SendResult<String, String>> brokerAck() {
        return CompletableFuture.completedFuture(null);
    }

    private ConsumerRecord<String, String> event() {
        return new ConsumerRecord<>(EmailListener.TOPIC, 0, 0, eventId.toString(), """
                {"eventId":"%s","version":1,"type":"REPORT_MATCH_FOUND","occurredAt":"%s","matchId":"%s",
                 "recipientEmail":"alice@example.test","reportId":"%s","matchedReportId":"%s"}
                """.formatted(eventId, NOW, matchId, reportId, matchedReportId));
    }
}
