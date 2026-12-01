package pl.szymonprofic.foundlybackend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.*;
import java.util.UUID;

public record ReportResponse(
        @Schema(description = "Identyfikator zgłoszenia") UUID id,
        @Schema(description = "Nazwa przedmiotu") String title,
        @Schema(description = "Rodzaj zgłoszenia", allowableValues = {"lost", "found"}) String type,
        @Schema(description = "Nazwa kategorii") String category,
        @Schema(description = "Stabilny kod kategorii") String categoryCode,
        @Schema(description = "Czytelna etykieta lokalizacji") String location,
        @Schema(description = "Data zdarzenia") LocalDate date,
        @Schema(description = "Kolor przedmiotu; pusty tekst oznacza brak podanej barwy") String color,
        @Schema(description = "Opis przedmiotu i zdarzenia") String description,
        @Schema(description = "Czy zalogowany użytkownik jest autorem zgłoszenia") boolean owner,
        @Schema(description = "Czy zgłoszenie zostało zakończone") boolean recovered,
        @Schema(description = "Status zgłoszenia", allowableValues = {"ACTIVE", "RESOLVED"}) String status,
        @Schema(description = "Wersja do kontroli równoczesnych zmian") long version,
        @Schema(description = "Czas utworzenia w UTC") Instant createdAt,
        @Schema(description = "Czas ostatniej aktualizacji w UTC") Instant updatedAt,
        @Schema(description = "Czas zakończenia; null dla aktywnego zgłoszenia") Instant resolvedAt,
        @Schema(description = "Etykieta i współrzędne dostępne autorowi w szczegółach") ReportLocation editableLocation,
        @Schema(description = "Publiczny punkt zdarzenia do prezentacji na mapie; na listach null") ReportLocationPoint locationPoint) {}
