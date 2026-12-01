package pl.szymonprofic.foundlybackend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

public record UpdateReportRequest(
        @Schema(description = "Oczekiwana wersja z ostatniej odpowiedzi API; nieaktualna wersja daje 409", example = "0", minimum = "0")
        @NotNull @PositiveOrZero Long version,
        @Schema(description = "Pełny zestaw edytowalnych pól zgłoszenia")
        @NotNull @Valid ReportContent content) {}
