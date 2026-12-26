package com.ecotrack.operations;

import com.ecotrack.api.ApiModels.BinRequest;
import com.ecotrack.api.ApiModels.BinResponse;
import com.ecotrack.api.ApiModels.CollectionRequest;
import com.ecotrack.api.ApiModels.CollectionResponse;
import com.ecotrack.api.ApiModels.CollectorResponse;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.sql.Statement;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.List;

import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@Service
public class BinService {
    private final JdbcTemplate jdbc;

    public BinService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<BinResponse> listBins() {
        return jdbc.query(
            "SELECT bin_code, location, category, capacity_litres, fill_percent, last_emptied_at " +
                "FROM waste_bins ORDER BY fill_percent DESC, bin_code",
            (result, row) -> new BinResponse(
                result.getString("bin_code"),
                result.getString("location"),
                result.getString("category"),
                result.getInt("capacity_litres"),
                result.getBigDecimal("fill_percent"),
                result.getObject("last_emptied_at", LocalDateTime.class)));
    }

    public BinResponse addBin(BinRequest request) {
        try {
            jdbc.update(
                "INSERT INTO waste_bins (bin_code, location, category, capacity_litres, fill_percent) " +
                    "VALUES (?, ?, ?, ?, ?)",
                request.id().trim().toUpperCase(),
                request.location().trim(),
                request.category(),
                request.capacity(),
                request.fill());
        } catch (org.springframework.dao.DuplicateKeyException error) {
            throw new ResponseStatusException(CONFLICT, "A bin with this ID already exists.");
        }
        return findBin(request.id());
    }

    public BinResponse updateFill(String binCode, java.math.BigDecimal fill) {
        int changed = jdbc.update(
            "UPDATE waste_bins SET fill_percent = ? WHERE bin_code = ?",
            fill,
            binCode);
        if (changed == 0) {
            throw new ResponseStatusException(NOT_FOUND, "Bin not found.");
        }
        return findBin(binCode);
    }

    public List<CollectorResponse> listCollectors() {
        return jdbc.query(
            "SELECT id, name FROM collectors WHERE active = TRUE ORDER BY name",
            (result, row) -> new CollectorResponse(result.getLong("id"), result.getString("name")));
    }

    @Transactional
    public CollectionResponse recordCollection(
        String binCode,
        CollectionRequest request,
        long operatorId
    ) {
        BinResponse bin = findBinForUpdate(binCode);
        if (bin.fill().signum() == 0) {
            throw new ResponseStatusException(CONFLICT, "This bin is already marked empty.");
        }
        String collectorName = findActiveCollector(request.collectorId());
        long databaseBinId = jdbc.queryForObject(
            "SELECT id FROM waste_bins WHERE bin_code = ?",
            Long.class,
            bin.id());
        LocalDateTime collectedAt = LocalDateTime.now();

        jdbc.update(
            "UPDATE waste_bins SET fill_percent = 0, last_emptied_at = ? WHERE bin_code = ?",
            collectedAt,
            binCode);

        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement(
                "INSERT INTO collections (bin_id, collector_id, recorded_by, collected_at, weight_kg) " +
                    "VALUES (?, ?, ?, ?, ?)",
                Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, databaseBinId);
            statement.setLong(2, request.collectorId());
            statement.setLong(3, operatorId);
            statement.setObject(4, collectedAt);
            if (request.weightKg() == null) {
                statement.setNull(5, Types.DECIMAL);
            } else {
                statement.setBigDecimal(5, request.weightKg());
            }
            return statement;
        }, keyHolder);

        Number generatedId = keyHolder.getKey();
        if (generatedId == null) {
            throw new IllegalStateException("The collection record was not created.");
        }
        return new CollectionResponse(
            generatedId.longValue(),
            bin.id(),
            bin.location(),
            bin.category(),
            request.weightKg(),
            collectorName,
            collectedAt,
            "Completed");
    }

    public List<CollectionResponse> recentCollections(int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 100));
        return jdbc.query(
            "SELECT c.id, b.bin_code, b.location, b.category, c.weight_kg, " +
                "COALESCE(cl.name, 'City crew') AS collector_name, c.collected_at " +
                "FROM collections c " +
                "JOIN waste_bins b ON b.id = c.bin_id " +
                "LEFT JOIN collectors cl ON cl.id = c.collector_id " +
                "ORDER BY c.collected_at DESC, c.id DESC LIMIT ?",
            (result, row) -> new CollectionResponse(
                result.getLong("id"),
                result.getString("bin_code"),
                result.getString("location"),
                result.getString("category"),
                result.getBigDecimal("weight_kg"),
                result.getString("collector_name"),
                result.getObject("collected_at", LocalDateTime.class),
                "Completed"),
            safeLimit);
    }

    private BinResponse findBin(String binCode) {
        try {
            return jdbc.queryForObject(
                "SELECT bin_code, location, category, capacity_litres, fill_percent, last_emptied_at " +
                    "FROM waste_bins WHERE bin_code = ?",
                (result, row) -> new BinResponse(
                    result.getString("bin_code"),
                    result.getString("location"),
                    result.getString("category"),
                    result.getInt("capacity_litres"),
                    result.getBigDecimal("fill_percent"),
                    result.getObject("last_emptied_at", LocalDateTime.class)),
                binCode.trim().toUpperCase());
        } catch (EmptyResultDataAccessException error) {
            throw new ResponseStatusException(NOT_FOUND, "Bin not found.");
        }
    }

    private BinResponse findBinForUpdate(String binCode) {
        try {
            return jdbc.queryForObject(
                "SELECT bin_code, location, category, capacity_litres, fill_percent, last_emptied_at " +
                    "FROM waste_bins WHERE bin_code = ? FOR UPDATE",
                (result, row) -> new BinResponse(
                    result.getString("bin_code"),
                    result.getString("location"),
                    result.getString("category"),
                    result.getInt("capacity_litres"),
                    result.getBigDecimal("fill_percent"),
                    result.getObject("last_emptied_at", LocalDateTime.class)),
                binCode.trim().toUpperCase());
        } catch (EmptyResultDataAccessException error) {
            throw new ResponseStatusException(NOT_FOUND, "Bin not found.");
        }
    }

    private String findActiveCollector(long collectorId) {
        try {
            return jdbc.queryForObject(
                "SELECT name FROM collectors WHERE id = ? AND active = TRUE",
                String.class,
                collectorId);
        } catch (EmptyResultDataAccessException error) {
            throw new ResponseStatusException(NOT_FOUND, "Active collector not found.");
        }
    }
}
