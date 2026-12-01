package pl.szymonprofic.foundlybackend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record PageResponse<T>(
        @Schema(description = "Elementy bieżącej strony") List<T> content,
        @Schema(description = "Numer strony, numeracja zaczyna się od 0") int page,
        @Schema(description = "Maksymalna liczba elementów na stronie") int size,
        @Schema(description = "Łączna liczba wyników po zastosowaniu filtrów") long totalElements,
        @Schema(description = "Łączna liczba stron") long totalPages) {
    public static <T> PageResponse<T> of(List<T> items, int page, int size, long total) {
        return new PageResponse<>(items, page, size, total, (total + size - 1) / size);
    }
}
