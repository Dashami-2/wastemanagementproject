package com.ecotrack.api;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class ApiModels {
    private ApiModels() {
    }

    public record LoginRequest(
        @NotBlank @Email @Size(max = 190) String email,
        @NotBlank String password
    ) {
    }

    public record RegisterRequest(
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Email @Size(max = 190) String email,
        @NotBlank @Size(min = 8, max = 72) String password
    ) {
    }

    public record OperatorResponse(long id, String name, String email) {
    }

    public record BinRequest(
        @NotBlank @Size(max = 32) @Pattern(regexp = "[A-Za-z0-9-]+") String id,
        @NotBlank @Size(max = 160) String location,
        @NotBlank @Pattern(regexp = "Organic|Recyclable|Plastic|Other") String category,
        @NotNull @Min(1) Integer capacity,
        @NotNull @DecimalMin("0.0") @DecimalMax("100.0") BigDecimal fill
    ) {
    }

    public record FillRequest(
        @NotNull @DecimalMin("0.0") @DecimalMax("100.0") BigDecimal fill
    ) {
    }

    public record CollectionRequest(
        @NotNull Long collectorId,
        @DecimalMin(value = "0.0", inclusive = false) BigDecimal weightKg
    ) {
    }

    public record BinResponse(
        String id,
        String location,
        String category,
        int capacity,
        BigDecimal fill,
        LocalDateTime lastPickup
    ) {
    }

    public record CollectorResponse(long id, String name) {
    }

    public record CollectionResponse(
        long id,
        String binId,
        String location,
        String category,
        BigDecimal weightKg,
        String collector,
        LocalDateTime collectedAt,
        String status
    ) {
    }

    public record DailyTotal(LocalDate day, BigDecimal weightKg) {
    }

    public record CategoryTotal(String category, BigDecimal weightKg) {
    }

    public record DashboardResponse(
        long totalBins,
        long pickupsToday,
        long urgentPickups,
        long activeCollectors,
        BigDecimal rangeTotalKg,
        BigDecimal weeklyTotalKg,
        List<DailyTotal> dailyTotals,
        List<CategoryTotal> categoryTotals
    ) {
    }
}
