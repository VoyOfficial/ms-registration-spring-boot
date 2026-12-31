package br.voy.infrastructure.repository.relational;

import br.voy.domain.entity.SearchSnapshot;
import br.voy.domain.ports.SearchSnapshotPort;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JdbcSearchSnapshotAdapter implements SearchSnapshotPort {

    static final long SNAPSHOT_LOCK_KEY = 940047L;

    private final Logger logger = LoggerFactory.getLogger(this.getClass());
    private final JdbcTemplate jdbcTemplate;
    private final int maxSnapshots;

    @Autowired
    public JdbcSearchSnapshotAdapter(
            JdbcTemplate jdbcTemplate,
            @Value("${voy.places.search.snapshot-max:200}") int maxSnapshots) {
        this.jdbcTemplate = jdbcTemplate;
        this.maxSnapshots = maxSnapshots;
    }

    public JdbcSearchSnapshotAdapter(JdbcTemplate jdbcTemplate) {
        this(jdbcTemplate, MAX_SNAPSHOTS);
    }

    @Override
    @Transactional
    public Optional<String> put(List<Long> placeIds, long expiresAtEpochMillis) {
        jdbcTemplate.query(
                "SELECT pg_advisory_xact_lock(?)",
                rs -> {
                    return null;
                },
                SNAPSHOT_LOCK_KEY);
        purgeExpired(System.currentTimeMillis());
        evictOldestUntilRoom();
        Integer count =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.search_snapshot", Integer.class);
        if (maxSnapshots <= 0 || (count != null && count >= maxSnapshots)) {
            return Optional.empty();
        }
        String id = UUID.randomUUID().toString();
        jdbcTemplate.update(
                "INSERT INTO registration.search_snapshot (id, place_ids, expires_at) VALUES (?, ?, ?)",
                id,
                join(placeIds),
                Timestamp.from(Instant.ofEpochMilli(expiresAtEpochMillis)));
        return Optional.of(id);
    }

    @Override
    public Optional<SearchSnapshot> get(String key, long nowEpochMillis) {
        if (key == null || key.isBlank()) {
            return Optional.empty();
        }
        List<SearchSnapshot> found =
                jdbcTemplate.query(
                        "SELECT id, place_ids, expires_at FROM registration.search_snapshot WHERE id = ?",
                        (rows, index) -> {
                            try {
                                return SearchSnapshot.builder()
                                        .id(rows.getString("id"))
                                        .placeIds(split(rows.getString("place_ids")))
                                        .expiresAtEpochMillis(
                                                rows.getTimestamp("expires_at").getTime())
                                        .build();
                            } catch (RuntimeException ex) {
                                logger.warn(
                                        "SEARCH SNAPSHOT - corrupt snapshot row id={}",
                                        rows.getString("id"));
                                return null;
                            }
                        },
                        key);
        if (found.isEmpty() || found.get(0) == null) {
            return Optional.empty();
        }
        SearchSnapshot snapshot = found.get(0);
        if (snapshot.getExpiresAtEpochMillis() <= nowEpochMillis) {
            jdbcTemplate.update("DELETE FROM registration.search_snapshot WHERE id = ?", key);
            return Optional.empty();
        }
        return Optional.of(snapshot);
    }

    @Override
    @Transactional
    public void purgeExpired(long nowEpochMillis) {
        jdbcTemplate.update(
                "DELETE FROM registration.search_snapshot WHERE expires_at <= ?",
                Timestamp.from(Instant.ofEpochMilli(nowEpochMillis)));
    }

    int maxSnapshots() {
        return maxSnapshots;
    }

    private void evictOldestUntilRoom() {
        if (maxSnapshots <= 0) {
            return;
        }
        Integer count =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.search_snapshot", Integer.class);
        while (count != null && count >= maxSnapshots) {
            int deleted =
                    jdbcTemplate.update(
                            "DELETE FROM registration.search_snapshot WHERE id = ("
                                    + "SELECT id FROM registration.search_snapshot ORDER BY expires_at ASC, id ASC LIMIT 1)");
            if (deleted == 0) {
                return;
            }
            count =
                    jdbcTemplate.queryForObject(
                            "SELECT COUNT(*) FROM registration.search_snapshot", Integer.class);
        }
    }

    private static String join(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return "";
        }
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < ids.size(); i++) {
            if (i > 0) {
                text.append(',');
            }
            text.append(ids.get(i));
        }
        return text.toString();
    }

    private static List<Long> split(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        List<Long> ids = new ArrayList<>();
        for (String part : text.split(",")) {
            if (!part.isBlank()) {
                ids.add(Long.parseLong(part.trim()));
            }
        }
        return ids;
    }
}
