package pl.szymonprofic.notifications;

import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.UUID;

record EmailEvent(UUID eventId, int version, String type, Instant occurredAt, UUID matchId,
                  String recipientEmail, UUID reportId, UUID matchedReportId) {
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            .build();

    static EmailEvent parse(String key, String payload) {
        try {
            var event = payload == null ? null : JSON.readValue(payload, EmailEvent.class);
            if (event == null || event.eventId == null || !event.eventId.toString().equals(key)
                    || event.version != 1 || !"REPORT_MATCH_FOUND".equals(event.type)
                    || event.occurredAt == null || event.matchId == null
                    || event.reportId == null || event.matchedReportId == null
                    || event.reportId.equals(event.matchedReportId)) {
                throw new IllegalArgumentException("INVALID_MATCH_EVENT");
            }
            address(event.recipientEmail);
            return event;
        } catch (JacksonException exception) {
            throw new IllegalArgumentException("INVALID_JSON");
        } catch (AddressException exception) {
            throw new IllegalArgumentException("INVALID_RECIPIENT");
        }
    }

    static InternetAddress address(String value) throws AddressException {
        if (value == null || value.length() > 254 || value.indexOf('@') < 1
                || value.chars().anyMatch(Character::isISOControl)) {
            throw new AddressException("Expected one email address");
        }
        var address = new InternetAddress(value, true);
        address.validate();
        if (!value.equals(address.getAddress()) || address.isGroup()) {
            throw new AddressException("Expected one email address");
        }
        return address;
    }
}
