package pl.szymonprofic.foundlybackend.controllers;

import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springdoc.core.annotations.ParameterObject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import pl.szymonprofic.foundlybackend.dto.*;
import pl.szymonprofic.foundlybackend.services.ReportService;
import pl.szymonprofic.foundlybackend.services.CurrentUserService;
import pl.szymonprofic.foundlybackend.services.ReportMatchService;
import java.math.BigDecimal;
import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
@Tag(name = "Zgłoszenia", description = "Wyszukiwanie i zarządzanie zgłoszeniami zagubionych oraz znalezionych przedmiotów")
public class ReportController {
    private final ReportService reports;
    private final CurrentUserService users;
    private final ReportMatchService matches;

    @GetMapping
    @Operation(summary = "Pobierz listę zgłoszeń",
            description = "Publiczne wyszukiwanie zgłoszeń z filtrami, stronicowaniem i sortowaniem. "
                    + "Domyślnie zwraca aktywne zgłoszenia; po podaniu promienia sortuje wyniki od najbliższych.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Strona zgłoszeń"),
            @ApiResponse(responseCode = "400", description = "Niepoprawne filtry lub parametry stronicowania")
    })
    public PageResponse<ReportResponse> list(@ParameterObject @Valid @ModelAttribute ReportFilter filter,
            @Parameter(description = "Numer strony, numeracja zaczyna się od 0", example = "0")
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @Parameter(description = "Liczba wyników na stronie; zakres 1–100", example = "20")
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @AuthenticationPrincipal Jwt jwt) {
        return reports.list(filter, jwt, page, size);
    }

    @GetMapping("/mine")
    @Operation(summary = "Pobierz własne zgłoszenia",
            description = "Zwraca zgłoszenia zalogowanego użytkownika. Autor jest ustalany z access tokenu, "
                    + "a nie z parametru żądania. Obsługuje te same filtry i stronicowanie co lista publiczna.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Strona własnych zgłoszeń"),
            @ApiResponse(responseCode = "400", description = "Niepoprawne filtry lub parametry stronicowania"),
            @ApiResponse(responseCode = "401", description = "Brak poprawnego access tokenu")
    })
    public PageResponse<ReportResponse> mine(@ParameterObject @Valid @ModelAttribute ReportFilter filter,
            @Parameter(description = "Numer strony, numeracja zaczyna się od 0", example = "0")
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @Parameter(description = "Liczba wyników na stronie; zakres 1–100", example = "20")
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @AuthenticationPrincipal Jwt jwt) {
        return reports.mine(filter, users.require(jwt).getId(), jwt, page, size);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Pobierz szczegóły zgłoszenia",
            description = "Publiczny odczyt zgłoszenia. Odpowiedź zawiera punkt lokalizacji do wyświetlenia na mapie; "
                    + "edytowalna lokalizacja jest zwracana wyłącznie autorowi.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Szczegóły zgłoszenia"),
            @ApiResponse(responseCode = "400", description = "Identyfikator nie jest poprawnym UUID"),
            @ApiResponse(responseCode = "404", description = "Nie znaleziono zgłoszenia")
    })
    public ReportResponse get(@Parameter(description = "Identyfikator zgłoszenia", example = "2c1313de-893a-42a2-87f6-41ee004d7c63")
                              @PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return reports.get(id, jwt);
    }

    @GetMapping("/{id}/matches")
    @Operation(summary = "Pobierz aktualne dopasowania własnego zgłoszenia",
            description = "Wymaga access tokenu autora zgłoszenia. Zwraca stronę aktualnych dopasowań "
                    + "posortowaną od najwyższej oceny. Pusta lista może oznaczać, że analiza jeszcze trwa.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Strona aktualnych dopasowań"),
            @ApiResponse(responseCode = "400", description = "Niepoprawny identyfikator lub parametry stronicowania"),
            @ApiResponse(responseCode = "401", description = "Brak poprawnego access tokenu"),
            @ApiResponse(responseCode = "403", description = "Zgłoszenie należy do innego użytkownika"),
            @ApiResponse(responseCode = "404", description = "Nie znaleziono zgłoszenia")
    })
    public PageResponse<ReportMatchResponse> matches(
            @Parameter(description = "Identyfikator własnego zgłoszenia", example = "2c1313de-893a-42a2-87f6-41ee004d7c63")
            @PathVariable UUID id,
            @Parameter(description = "Numer strony, numeracja zaczyna się od 0", example = "0")
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @Parameter(description = "Liczba wyników na stronie; zakres 1–100", example = "20")
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) @DecimalMin("0") @DecimalMax("1") BigDecimal scoreAbove,
            @AuthenticationPrincipal Jwt jwt) {
        return matches.list(id, jwt, page, size, scoreAbove);
    }

    @PostMapping
    @Operation(summary = "Utwórz zgłoszenie",
            description = "Tworzy zgłoszenie zagubienia lub znalezienia dla zalogowanego użytkownika. "
                    + "Autor i początkowy status są ustalane przez backend.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Zgłoszenie utworzone; nagłówek Location wskazuje jego adres"),
            @ApiResponse(responseCode = "400", description = "Niepoprawne lub niekompletne dane zgłoszenia"),
            @ApiResponse(responseCode = "401", description = "Brak poprawnego access tokenu")
    })
    public ResponseEntity<ReportResponse> create(@Valid @RequestBody CreateReportRequest request,
                                                @AuthenticationPrincipal Jwt jwt) {
        var report = reports.create(request, users.require(jwt), jwt);
        return ResponseEntity.created(URI.create("/api/reports/" + report.id())).body(report);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Edytuj własne zgłoszenie",
            description = "Zastępuje edytowalne pola zgłoszenia. Wymaga aktualnej wartości version; "
                    + "zgłoszenia zakończone nie mogą być edytowane.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Zgłoszenie zaktualizowane"),
            @ApiResponse(responseCode = "400", description = "Niepoprawne dane zgłoszenia"),
            @ApiResponse(responseCode = "401", description = "Brak poprawnego access tokenu"),
            @ApiResponse(responseCode = "403", description = "Zgłoszenie należy do innego użytkownika"),
            @ApiResponse(responseCode = "404", description = "Nie znaleziono zgłoszenia"),
            @ApiResponse(responseCode = "409", description = "Wersja jest nieaktualna lub zgłoszenie jest zakończone")
    })
    public ReportResponse update(@Parameter(description = "Identyfikator własnego zgłoszenia", example = "2c1313de-893a-42a2-87f6-41ee004d7c63")
                                 @PathVariable UUID id, @Valid @RequestBody UpdateReportRequest request,
                                 @AuthenticationPrincipal Jwt jwt) {
        return reports.update(id, request, jwt);
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Zakończ własne zgłoszenie",
            description = "Przenosi aktywne zgłoszenie do statusu RESOLVED. Operacja jest idempotentna.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Zgłoszenie zakończone"),
            @ApiResponse(responseCode = "400", description = "Niepoprawne dane zmiany statusu"),
            @ApiResponse(responseCode = "401", description = "Brak poprawnego access tokenu"),
            @ApiResponse(responseCode = "403", description = "Zgłoszenie należy do innego użytkownika"),
            @ApiResponse(responseCode = "404", description = "Nie znaleziono zgłoszenia"),
            @ApiResponse(responseCode = "409", description = "Wersja zgłoszenia jest nieaktualna")
    })
    public ReportResponse resolve(@Parameter(description = "Identyfikator własnego zgłoszenia", example = "2c1313de-893a-42a2-87f6-41ee004d7c63")
                                  @PathVariable UUID id, @Valid @RequestBody ResolveReportRequest request,
                                  @AuthenticationPrincipal Jwt jwt) {
        return reports.resolve(id, request, jwt);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Usuń własne zgłoszenie",
            description = "Trwale usuwa zgłoszenie autora. Wymaga parametru version z aktualnej odpowiedzi API.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Zgłoszenie usunięte; odpowiedź nie zawiera body"),
            @ApiResponse(responseCode = "400", description = "Niepoprawny identyfikator lub parametr version"),
            @ApiResponse(responseCode = "401", description = "Brak poprawnego access tokenu"),
            @ApiResponse(responseCode = "403", description = "Zgłoszenie należy do innego użytkownika"),
            @ApiResponse(responseCode = "404", description = "Nie znaleziono zgłoszenia"),
            @ApiResponse(responseCode = "409", description = "Wersja zgłoszenia jest nieaktualna")
    })
    public ResponseEntity<Void> delete(
                                       @Parameter(description = "Identyfikator własnego zgłoszenia", example = "2c1313de-893a-42a2-87f6-41ee004d7c63")
                                       @PathVariable UUID id,
                                       @Parameter(description = "Oczekiwana wersja zgłoszenia; znajdziesz ją w odpowiedzi API", example = "0")
                                       @RequestParam @Min(0) long version,
                                       @AuthenticationPrincipal Jwt jwt) {
        reports.delete(id, version, jwt);
        return ResponseEntity.noContent().build();
    }

}
