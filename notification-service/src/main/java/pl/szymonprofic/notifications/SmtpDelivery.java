package pl.szymonprofic.notifications;

import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import org.eclipse.angus.mail.smtp.SMTPAddressFailedException;
import org.eclipse.angus.mail.smtp.SMTPSendFailedException;
import org.eclipse.angus.mail.smtp.SMTPSenderFailedException;
import org.eclipse.angus.mail.smtp.SMTPTransport;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

@Component
@ConditionalOnProperty(name = "foundly.email.send-enabled", havingValue = "true")
class SmtpDelivery {
    private final JavaMailSenderImpl sender;
    private final InternetAddress from;

    SmtpDelivery(JavaMailSenderImpl sender, EmailProperties properties) throws MessagingException {
        this.sender = sender;
        this.from = EmailEvent.address(properties.from());
    }

    Result send(EmailEvent event, MatchEmailTemplate.Message content) {
        Transport transport = null;
        boolean sending = false;
        try {
            var message = createMessage(event, content);
            transport = sender.getSession().getTransport(sender.getProtocol() == null ? "smtp" : sender.getProtocol());
            transport.connect(sender.getHost(), sender.getPort(), sender.getUsername(), sender.getPassword());
            sending = true;
            transport.sendMessage(message, message.getAllRecipients());
            return new Result(DeliveryStatus.ACCEPTED, null);
        } catch (AuthenticationFailedException exception) {
            if (transport instanceof SMTPTransport smtp && smtp.getLastReturnCode() / 100 == 4) {
                return new Result(DeliveryStatus.RETRYABLE, "SMTP_" + smtp.getLastReturnCode());
            }
            return new Result(DeliveryStatus.FAILED, "SMTP_AUTHENTICATION");
        } catch (MessagingException exception) {
            return classify(exception, sending);
        } finally {
            if (transport != null) {
                try {
                    transport.close();
                } catch (MessagingException ignored) {
                    // Closing a connection cannot change the result of the SMTP transaction.
                }
            }
        }
    }

    MimeMessage createMessage(EmailEvent event, MatchEmailTemplate.Message content) throws MessagingException {
        var message = sender.createMimeMessage();
        String encoding = StandardCharsets.UTF_8.name();
        message.setFrom(from);
        message.setRecipient(Message.RecipientType.TO, EmailEvent.address(event.recipientEmail()));
        message.setSubject(content.subject(), encoding);

        var plain = new MimeBodyPart();
        plain.setText(content.plainText(), encoding);
        var html = new MimeBodyPart();
        html.setText(content.html(), encoding, "html");
        var alternatives = new MimeMultipart("alternative");
        alternatives.addBodyPart(plain);
        alternatives.addBodyPart(html);
        message.setContent(alternatives);
        message.saveChanges();
        return message;
    }

    static Result classify(MessagingException exception, boolean sending) {
        Exception cause = exception;
        while (cause instanceof MessagingException mail) {
            int code = switch (mail) {
                case SMTPAddressFailedException failure -> failure.getReturnCode();
                case SMTPSenderFailedException failure -> failure.getReturnCode();
                case SMTPSendFailedException failure -> failure.getReturnCode();
                default -> 0;
            };
            if (code >= 400 && code < 500) return new Result(DeliveryStatus.RETRYABLE, "SMTP_" + code);
            if (code >= 500 && code < 600) return new Result(DeliveryStatus.FAILED, "SMTP_" + code);
            cause = mail.getNextException();
        }
        return sending ? new Result(DeliveryStatus.UNKNOWN, "SMTP_RESPONSE_LOST")
                : new Result(DeliveryStatus.RETRYABLE, "SMTP_CONNECTION");
    }

    record Result(DeliveryStatus status, String error) {}
}
