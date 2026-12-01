package pl.szymonprofic.foundlybackend.controllers;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import pl.szymonprofic.foundlybackend.repositories.CategoryRepository;
import java.util.*;

@RestController
@RequiredArgsConstructor
@Tag(name = "Kategorie", description = "Słownik kategorii zgłoszeń")
public class CategoryController {
    private final CategoryRepository categories;
    public record CategoryResponse(
            @Schema(description = "Identyfikator kategorii") UUID id,
            @Schema(description = "Stabilny kod używany w żądaniach API", example = "KEYS") String code,
            @Schema(description = "Nazwa wyświetlana użytkownikowi", example = "Klucze") String name) {}

    @GetMapping("/api/categories")
    @Operation(summary = "Pobierz aktywne kategorie",
            description = "Zwraca słownik kategorii dostępnych przy tworzeniu i edycji zgłoszeń. Endpoint publiczny.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Lista aktywnych kategorii")
    })
    public List<CategoryResponse> list() {
        return categories.findByActiveTrueOrderBySortOrderAsc().stream()
                .map(c -> new CategoryResponse(c.getId(), c.getCode(), c.getName())).toList();
    }
}
