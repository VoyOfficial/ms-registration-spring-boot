package br.voy.infrastructure.repository.relational;

import br.voy.domain.entity.DiscoverSnapshot;
import br.voy.domain.ports.DiscoverSnapshotPort;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JdbcDiscoverSnapshotAdapter implements DiscoverSnapshotPort {

    private final JdbcTemplate jdbcTemplate;

    public JdbcDiscoverSnapshotAdapter(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    @Transactional
    public Optional<String> put(
            List<Long> placeIds, List<Long> lastResortIds, long expiresAtEpochMillis) {
        jdbcTemplate.execute(
                "LOCK TABLE registration.discover_snapshot IN SHARE ROW EXCLUSIVE MODE");
        purgeExpired(System.currentTimeMillis());
        Integer count =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.discover_snapshot", Integer.class);
        if (count != null && count >= MAX_SNAPSHOTS) {
            return Optional.empty();
        }
        String id = UUID.randomUUID().toString();
        jdbcTemplate.update(
                "INSERT INTO registration.discover_snapshot (id, place_ids, last_resort_ids, expires_at) VALUES (?, ?, ?, ?)",
                id,
                join(cap(placeIds)),
                join(cap(lastResortIds)),
                Timestamp.from(Instant.ofEpochMilli(expiresAtEpochMillis)));
        return Optional.of(id);
    }

    @Override
    public Optional<DiscoverSnapshot> get(String key, long nowEpochMillis) {
        if (key == null || key.isBlank()) {
            return Optional.empty();
        }
        List<DiscoverSnapshot> found =
                jdbcTemplate.query(
                        "SELECT id, place_ids, last_resort_ids, expires_at FROM registration.discover_snapshot WHERE id = ?",
                        (rows, index) -> {
                            try {
                                return DiscoverSnapshot.builder()
                                        .id(rows.getString("id"))
                                        .placeIds(split(rows.getString("place_ids")))
                                        .lastResortIds(split(rows.getString("last_resort_ids")))
                                        .expiresAtEpochMillis(
                                                rows.getTimestamp("expires_at").getTime())
                                        .build();
                            } catch (RuntimeException ex) {
                                return null;
                            }
                        },
                        key);
        if (found.isEmpty() || found.get(0) == null) {
            return Optional.empty();
        }
        DiscoverSnapshot snapshot = found.get(0);
        if (snapshot.getExpiresAtEpochMillis() <= nowEpochMillis) {
            jdbcTemplate.update("DELETE FROM registration.discover_snapshot WHERE id = ?", key);
            return Optional.empty();
        }
        return Optional.of(snapshot);
    }

    @Override
    @Transactional
    public void purgeExpired(long nowEpochMillis) {
        jdbcTemplate.update(
                "DELETE FROM registration.discover_snapshot WHERE expires_at <= ?",
                Timestamp.from(Instant.ofEpochMilli(nowEpochMillis)));
    }

    private static List<Long> cap(List<Long> ids) {
        if (ids == null) {
            return List.of();
        }
        return ids.subList(0, Math.min(ids.size(), MAX_IDS));
    }

    private static String join(List<Long> ids) {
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
