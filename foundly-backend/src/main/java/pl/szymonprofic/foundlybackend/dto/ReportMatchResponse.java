package pl.szymonprofic.foundlybackend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record ReportMatchResponse(
        @Schema(description = "Identyfikator pary dopasowania") UUID id,
        @Schema(description = "Stan decyzji dla dopasowania", example = "PROPOSED") String status,
        @Schema(description = "Ocena rankingu od 0 do 1; nie jest prawdopodobieństwem własności", minimum = "0", maximum = "1") double finalScore,
        @Schema(description = "Składowe i kompletność oceny") Scores scores,
        @Schema(description = "Przybliżona odległość między miejscami w metrach") Long approximateDistanceMeters,
        @Schema(description = "Liczba dni między datą zgubienia a znalezienia") Long daysAfterLoss,
        @Schema(description = "Czas utworzenia dopasowania w UTC") Instant createdAt,
        @Schema(description = "Czas ostatniej aktualizacji w UTC") Instant updatedAt,
        @Schema(description = "Skrót drugiego zgłoszenia; bez autora i danych kontaktowych") MatchedReport report) {
    public record Scores(
            @Schema(description = "Podobieństwo semantyczne w skali 0–1") double semantic,
            @Schema(description = "Ocena zgodności lokalizacji; null przy braku danych") Double location,
            @Schema(description = "Ocena zgodności daty; null przy braku danych") Double date,
            @Schema(description = "Ocena zgodności kategorii; null przy braku danych") Double category,
            @Schema(description = "Udział dostępnych składowych w pełnej ocenie") double evidenceCoverage) {}

    public record MatchedReport(
            @Schema(description = "Identyfikator drugiego zgłoszenia") UUID id,
            @Schema(description = "Nazwa przedmiotu") String title,
            @Schema(description = "Rodzaj zgłoszenia", allowableValues = {"lost", "found"}) String type,
            @Schema(description = "Kod kategorii") String categoryCode,
            @Schema(description = "Nazwa kategorii") String category,
            @Schema(description = "Etykieta lokalizacji") String location,
            @Schema(description = "Data zdarzenia") LocalDate date,
            @Schema(description = "Kolor przedmiotu") String color) {}
}
