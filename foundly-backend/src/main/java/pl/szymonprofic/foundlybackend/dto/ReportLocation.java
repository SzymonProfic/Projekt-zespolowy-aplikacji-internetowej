package pl.szymonprofic.foundlybackend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;

public record ReportLocation(
        @Schema(description = "Czytelna nazwa miejsca zdarzenia", example = "Kraków, Stare Miasto", minLength = 3, maxLength = 255)
        @NotBlank @Size(min = 3, max = 255) String label,
        @Schema(description = "Długość geograficzna WGS 84", minimum = "-180", maximum = "180", example = "19.937")
        @NotNull @DecimalMin("-180") @DecimalMax("180") Double longitude,
        @Schema(description = "Szerokość geograficzna WGS 84", minimum = "-90", maximum = "90", example = "50.061")
        @NotNull @DecimalMin("-90") @DecimalMax("90") Double latitude) {
    public ReportLocation { if (label != null) label = label.strip(); }
}
