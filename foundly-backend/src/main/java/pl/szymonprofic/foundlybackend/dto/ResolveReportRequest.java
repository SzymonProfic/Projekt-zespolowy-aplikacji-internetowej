package pl.szymonprofic.foundlybackend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;

public record ResolveReportRequest(
        @Schema(description = "Oczekiwana wersja zgłoszenia", example = "0", minimum = "0")
        @NotNull @PositiveOrZero Long version,
        @Schema(description = "Docelowy status; jedyna dozwolona wartość to RESOLVED", allowableValues = {"RESOLVED"}, example = "RESOLVED")
        @NotNull @Pattern(regexp = "RESOLVED") String status) {}
