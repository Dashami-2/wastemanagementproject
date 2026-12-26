package com.ecotrack.dashboard;

import com.ecotrack.api.ApiModels.CategoryTotal;
import com.ecotrack.api.ApiModels.DailyTotal;
import com.ecotrack.api.ApiModels.DashboardResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.springframework.http.HttpStatus.BAD_REQUEST;

@Service
public class DashboardService {
    private final JdbcTemplate jdbc;

    public DashboardService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public DashboardResponse getDashboard(String range) {
        LocalDate today = LocalDate.now();
        LocalDate startDate = switch (range) {
            case "7d" -> today.minusDays(6);
            case "30d" -> today.minusDays(29);
            case "year" -> today.withDayOfYear(1);
            default -> throw new ResponseStatusException(BAD_REQUEST, "Unsupported dashboard date range.");
        };
        LocalDate weekStart = today.minusDays(6);
        LocalDateTime dayStart = today.atStartOfDay();
        LocalDateTime tomorrowStart = today.plusDays(1).atStartOfDay();

        long totalBins = count("SELECT COUNT(*) FROM waste_bins");
        long pickupsToday = jdbc.queryForObject(
            "SELECT COUNT(*) FROM collections WHERE collected_at >= ? AND collected_at < ?",
            Long.class,
            dayStart,
            tomorrowStart);
        long urgentPickups = count("SELECT COUNT(*) FROM waste_bins WHERE fill_percent >= 85");
        long activeCollectors = count("SELECT COUNT(*) FROM collectors WHERE active = TRUE");

        BigDecimal rangeTotal = sumWeight(startDate.atStartOfDay(), tomorrowStart);
        BigDecimal weeklyTotal = sumWeight(weekStart.atStartOfDay(), tomorrowStart);

        Map<LocalDate, BigDecimal> dailyWeights = new LinkedHashMap<>();
        jdbc.query(
            "SELECT DATE(collected_at) AS collection_day, COALESCE(SUM(weight_kg), 0) AS weight_kg " +
                "FROM collections WHERE collected_at >= ? AND collected_at < ? " +
                "GROUP BY DATE(collected_at) ORDER BY collection_day",
            (result, row) -> {
                dailyWeights.put(result.getDate("collection_day").toLocalDate(), result.getBigDecimal("weight_kg"));
                return null;
            },
            weekStart.atStartOfDay(),
            tomorrowStart);

        List<DailyTotal> dailyTotals = new ArrayList<>();
        for (LocalDate date = weekStart; !date.isAfter(today); date = date.plusDays(1)) {
            dailyTotals.add(new DailyTotal(date, dailyWeights.getOrDefault(date, BigDecimal.ZERO)));
        }

        Map<String, BigDecimal> categoryWeights = new LinkedHashMap<>();
        categoryWeights.put("Organic", BigDecimal.ZERO);
        categoryWeights.put("Recyclable", BigDecimal.ZERO);
        categoryWeights.put("Plastic", BigDecimal.ZERO);
        categoryWeights.put("Other", BigDecimal.ZERO);
        jdbc.query(
            "SELECT b.category, COALESCE(SUM(c.weight_kg), 0) AS weight_kg " +
                "FROM collections c JOIN waste_bins b ON b.id = c.bin_id " +
                "WHERE c.collected_at >= ? AND c.collected_at < ? " +
                "GROUP BY b.category",
            (result, row) -> {
                categoryWeights.put(result.getString("category"), result.getBigDecimal("weight_kg"));
                return null;
            },
            weekStart.atStartOfDay(),
            tomorrowStart);

        List<CategoryTotal> categoryTotals = categoryWeights.entrySet().stream()
            .map(entry -> new CategoryTotal(entry.getKey(), entry.getValue()))
            .toList();

        return new DashboardResponse(
            totalBins,
            pickupsToday,
            urgentPickups,
            activeCollectors,
            rangeTotal,
            weeklyTotal,
            dailyTotals,
            categoryTotals);
    }

    private long count(String sql) {
        Long result = jdbc.queryForObject(sql, Long.class);
        return result == null ? 0 : result;
    }

    private BigDecimal sumWeight(LocalDateTime start, LocalDateTime end) {
        BigDecimal result = jdbc.queryForObject(
            "SELECT COALESCE(SUM(weight_kg), 0) FROM collections WHERE collected_at >= ? AND collected_at < ?",
            BigDecimal.class,
            start,
            end);
        return result == null ? BigDecimal.ZERO : result;
    }
}
