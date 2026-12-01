package pl.szymonprofic.foundlybackend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import java.time.LocalDate;

public record ReportFilter(
        @Schema(description = "Rodzaj zgłoszenia", allowableValues = {"lost", "found"})
        @Pattern(regexp = "lost|found") String type,
        @Schema(description = "Kod kategorii", example = "KEYS")
        @Size(max = 40) String categoryCode,
        @Schema(description = "Status; domyślnie ACTIVE", allowableValues = {"ACTIVE", "RESOLVED", "ALL"}, example = "ACTIVE")
        @Pattern(regexp = "ACTIVE|RESOLVED|ALL") String status,
        @Schema(description = "Początek zakresu daty zdarzenia, włącznie", example = "2026-06-01")
        LocalDate dateFrom,
        @Schema(description = "Koniec zakresu daty zdarzenia, włącznie", example = "2026-06-30")
        LocalDate dateTo,
        @Schema(description = "Fraza wyszukiwana w tytule i opisie", example = "niebieski brelok")
        @Size(max = 200) String q,
        @Schema(description = "Fragment etykiety lokalizacji", example = "Mokotów")
        @Size(max = 255) String location,
        @Schema(description = "Długość geograficzna środka wyszukiwania", minimum = "-180", maximum = "180", example = "21.0122")
        @DecimalMin("-180") @DecimalMax("180") Double longitude,
        @Schema(description = "Szerokość geograficzna środka wyszukiwania", minimum = "-90", maximum = "90", example = "52.2297")
        @DecimalMin("-90") @DecimalMax("90") Double latitude,
        @Schema(description = "Promień wyszukiwania w metrach; podawaj razem z longitude i latitude", minimum = "1", maximum = "100000", example = "5000")
        @DecimalMin("1") @DecimalMax("100000") Double radiusMeters) {}
