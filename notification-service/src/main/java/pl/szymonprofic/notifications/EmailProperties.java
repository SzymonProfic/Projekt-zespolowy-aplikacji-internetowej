package pl.szymonprofic.notifications;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.net.URI;
import java.nio.file.Path;

@Validated
@ConfigurationProperties("foundly.email")
record EmailProperties(boolean sendEnabled, @NotNull Path database, @NotBlank String from,
                       @NotNull URI frontendBaseUrl, @Min(1) @Max(10) int maxAttempts,
                       @Min(1) @Max(60) int retryDelaySeconds) {
    EmailProperties {
        if (frontendBaseUrl == null || frontendBaseUrl.getHost() == null
                || !("http".equals(frontendBaseUrl.getScheme()) || "https".equals(frontendBaseUrl.getScheme()))
                || frontendBaseUrl.getRawUserInfo() != null || frontendBaseUrl.getRawQuery() != null
                || frontendBaseUrl.getRawFragment() != null) {
            throw new IllegalArgumentException("Expected an HTTP(S) frontend base URL");
        }
    }
}
