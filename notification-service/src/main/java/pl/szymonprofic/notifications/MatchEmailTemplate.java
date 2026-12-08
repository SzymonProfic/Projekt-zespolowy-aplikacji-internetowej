package pl.szymonprofic.notifications;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Component
class MatchEmailTemplate {
    private static final String SUBJECT = "Foundly – nowe dopasowanie ogłoszenia";
    private final String frontendBaseUrl;
    private final String htmlTemplate;

    MatchEmailTemplate(EmailProperties properties) throws IOException {
        frontendBaseUrl = properties.frontendBaseUrl().toASCIIString().replaceFirst("/+$", "");
        htmlTemplate = new ClassPathResource("mail/report-match.html").getContentAsString(StandardCharsets.UTF_8);
    }

    Message render(EmailEvent event) {
        String matchesUrl = frontendBaseUrl + "/moje-ogloszenia/dopasowania?report=" + event.reportId();
        String plainText = """
                Nowe dopasowanie ogłoszenia

                Pojawiło się ogłoszenie, które może pasować do Twojego zgłoszenia. Porównaj szczegóły obu ogłoszeń w Foundly.

                Zobacz dopasowania: %s
                """.formatted(matchesUrl);
        String escapedUrl = matchesUrl.replace("&", "&amp;").replace("\"", "&quot;")
                .replace("<", "&lt;").replace(">", "&gt;");
        return new Message(SUBJECT, plainText, htmlTemplate.replace("{{matchesUrl}}", escapedUrl));
    }

    record Message(String subject, String plainText, String html) {}
}
