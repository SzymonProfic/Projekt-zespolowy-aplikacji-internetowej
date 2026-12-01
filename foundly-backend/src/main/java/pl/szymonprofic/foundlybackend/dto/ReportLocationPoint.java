package pl.szymonprofic.foundlybackend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record ReportLocationPoint(
        @Schema(description = "Szerokość geograficzna WGS 84", minimum = "-90", maximum = "90", example = "50.061") double latitude,
        @Schema(description = "Długość geograficzna WGS 84", minimum = "-180", maximum = "180", example = "19.937") double longitude) {}
