package pl.szymonprofic.foundlybackend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import pl.szymonprofic.foundlybackend.models.AppUser;
import java.time.Instant;
import java.util.UUID;

public record ProfileResponse(
        @Schema(description = "Lokalny identyfikator profilu Foundly") UUID id,
        @Schema(description = "Nazwa wyświetlana z profilu Keycloak") String displayName,
        @Schema(description = "Adres e-mail; null, jeśli nie został podany") String email,
        @Schema(description = "Czy adres e-mail został zweryfikowany w Keycloak") boolean emailVerified,
        @Schema(description = "Czas utworzenia profilu w UTC") Instant createdAt,
        @Schema(description = "Czas ostatniej synchronizacji profilu w UTC") Instant updatedAt) {
    public static ProfileResponse from(AppUser user) {
        return new ProfileResponse(user.getId(), user.getDisplayName(), user.getEmail(), user.isEmailVerified(),
                user.getCreatedAt(), user.getUpdatedAt());
    }
}
