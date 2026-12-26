package com.ecotrack.config;

import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Configuration
public class SampleDataInitializer {
    @Bean
    ApplicationRunner initializeSampleData(JdbcTemplate jdbc) {
        return args -> {
            if (count(jdbc, "collectors") == 0) {
                List.of("Rahul M.", "Anika S.", "Vikram K.", "Neha P.")
                    .forEach(name -> jdbc.update(
                        "INSERT INTO collectors (name, active) VALUES (?, TRUE)",
                        name));
            }

            if (count(jdbc, "waste_bins") == 0) {
                seedBin(jdbc, "BIN-1042", "Central Avenue", "Organic", 660, 94);
                seedBin(jdbc, "BIN-0837", "Green Park", "Plastic", 360, 88);
                seedBin(jdbc, "BIN-1251", "Market Road", "Recyclable", 660, 76);
                seedBin(jdbc, "BIN-0619", "Lake View", "Other", 240, 62);
                seedBin(jdbc, "BIN-0974", "Riverfront Walk", "Organic", 360, 41);
                seedBin(jdbc, "BIN-1130", "Civic Square", "Recyclable", 240, 28);
            }

            if (count(jdbc, "collections") == 0 && count(jdbc, "waste_bins") > 0) {
                List<Long> collectors = jdbc.query(
                    "SELECT id FROM collectors WHERE active = TRUE ORDER BY id",
                    (result, row) -> result.getLong("id"));
                if (!collectors.isEmpty()) {
                    seedCollection(jdbc, "BIN-1042", collectors.get(0), 86, 3);
                    seedCollection(jdbc, "BIN-0837", collectors.get(Math.min(1, collectors.size() - 1)), 54, 2);
                    seedCollection(jdbc, "BIN-1251", collectors.get(Math.min(2, collectors.size() - 1)), 112, 1);
                    seedCollection(jdbc, "BIN-0619", collectors.get(Math.min(3, collectors.size() - 1)), 38, 1);
                }
            }
        };
    }

    private void seedBin(
        JdbcTemplate jdbc,
        String code,
        String location,
        String category,
        int capacity,
        int fill
    ) {
        jdbc.update(
            "INSERT INTO waste_bins (bin_code, location, category, capacity_litres, fill_percent) " +
                "VALUES (?, ?, ?, ?, ?)",
            code,
            location,
            category,
            capacity,
            BigDecimal.valueOf(fill));
    }

    private void seedCollection(JdbcTemplate jdbc, String binCode, long collectorId, int weight, int daysAgo) {
        LocalDateTime collectedAt = LocalDateTime.now().minusDays(daysAgo).withHour(9).withMinute(0).withSecond(0);
        jdbc.update(
            "INSERT INTO collections (bin_id, collector_id, recorded_by, collected_at, weight_kg) " +
                "SELECT id, ?, NULL, ?, ? FROM waste_bins WHERE bin_code = ?",
            collectorId,
            collectedAt,
            BigDecimal.valueOf(weight),
            binCode);
    }

    private long count(JdbcTemplate jdbc, String table) {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Long.class);
        return count == null ? 0 : count;
    }
}
