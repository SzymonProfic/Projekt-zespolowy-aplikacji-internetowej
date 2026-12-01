package pl.szymonprofic.foundlybackend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDate;

public record CreateReportRequest(
        @Schema(description = "Rodzaj zgłoszenia", allowableValues = {"lost", "found"}, example = "found")
        @NotNull @Pattern(regexp = "lost|found") String type,
        @Schema(description = "Krótka nazwa przedmiotu", example = "Klucze z niebieskim brelokiem", minLength = 3, maxLength = 150)
        @NotBlank @Size(min = 3, max = 150) String title,
        @Schema(description = "Kod kategorii z GET /api/categories", example = "KEYS", maxLength = 40)
        @NotBlank @Size(max = 40) String categoryCode,
        @Schema(description = "Opis przedmiotu i okoliczności", example = "Znaleziono pęk kluczy przy ławce w parku.", minLength = 10, maxLength = 5000)
        @NotBlank @Size(min = 10, max = 5000) String description,
        @Schema(description = "Kolor przedmiotu; pole opcjonalne", example = "Niebieski", maxLength = 80)
        @Size(max = 80) String color,
        @Schema(description = "Data zdarzenia w formacie YYYY-MM-DD; nie może być datą przyszłą", example = "2026-06-18")
        @NotNull LocalDate eventDate,
        @Schema(description = "Etykieta i współrzędne miejsca zdarzenia")
        @NotNull @Valid ReportLocation location) {
    public CreateReportRequest {
        var normalized = new ReportContent(title, categoryCode, description, color, eventDate, location);
        title = normalized.title(); categoryCode = normalized.categoryCode();
        description = normalized.description(); color = normalized.color();
    }

    public ReportContent content() {
        return new ReportContent(title, categoryCode, description, color, eventDate, location);
    }
}
