package br.voy.infrastructure.repository.relational;

import br.voy.domain.entity.DiscoverSnapshot;
import br.voy.domain.ports.DiscoverSnapshotPort;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcDiscoverSnapshotAdapter implements DiscoverSnapshotPort {

    static final int MAX_SNAPSHOTS = 200;
    static final int MAX_IDS = 500;

    private final JdbcTemplate jdbcTemplate;

    public JdbcDiscoverSnapshotAdapter(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public String put(List<Long> placeIds, long expiresAtEpochMillis) {
        purgeExpired(System.currentTimeMillis());
        enforceCap();
        String id = UUID.randomUUID().toString();
        List<Long> capped =
                placeIds == null
                        ? List.of()
                        : placeIds.subList(0, Math.min(placeIds.size(), MAX_IDS));
        jdbcTemplate.update(
                "INSERT INTO registration.discover_snapshot (id, place_ids, expires_at) VALUES (?, ?, ?)",
                id,
                join(capped),
                new Timestamp(expiresAtEpochMillis));
        return id;
    }

    @Override
    public Optional<DiscoverSnapshot> get(String key, long nowEpochMillis) {
        if (key == null || key.isBlank()) {
            return Optional.empty();
        }
        List<DiscoverSnapshot> found =
                jdbcTemplate.query(
                        "SELECT id, place_ids, expires_at FROM registration.discover_snapshot WHERE id = ?",
                        (rows, index) ->
                                DiscoverSnapshot.builder()
                                        .id(rows.getString("id"))
                                        .placeIds(split(rows.getString("place_ids")))
                                        .expiresAtEpochMillis(
                                                rows.getTimestamp("expires_at").getTime())
                                        .build(),
                        key);
        if (found.isEmpty()) {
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
    public void purgeExpired(long nowEpochMillis) {
        jdbcTemplate.update(
                "DELETE FROM registration.discover_snapshot WHERE expires_at <= ?",
                new Timestamp(nowEpochMillis));
    }

    private void enforceCap() {
        Integer count =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.discover_snapshot", Integer.class);
        if (count == null || count < MAX_SNAPSHOTS) {
            return;
        }
        jdbcTemplate.update(
                "DELETE FROM registration.discover_snapshot WHERE id IN ("
                        + "SELECT id FROM registration.discover_snapshot ORDER BY expires_at ASC LIMIT ?)",
                count - MAX_SNAPSHOTS + 1);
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
