package br.voy.testsupport;

import br.voy.domain.entity.DiscoverSnapshot;
import br.voy.domain.ports.DiscoverSnapshotPort;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class DiscoverSnapshotStore implements DiscoverSnapshotPort {

    private final Map<String, DiscoverSnapshot> snapshots = new ConcurrentHashMap<>();
    private final int maxSnapshots;

    public DiscoverSnapshotStore() {
        this(MAX_SNAPSHOTS);
    }

    public DiscoverSnapshotStore(int maxSnapshots) {
        this.maxSnapshots = maxSnapshots;
    }

    @Override
    public Optional<String> put(
            List<Long> placeIds, List<Long> lastResortIds, long expiresAtEpochMillis) {
        purgeExpired(System.currentTimeMillis());
        if (snapshots.size() >= maxSnapshots) {
            return Optional.empty();
        }
        String key = UUID.randomUUID().toString();
        snapshots.put(
                key,
                DiscoverSnapshot.builder()
                        .id(key)
                        .placeIds(copy(placeIds))
                        .lastResortIds(copy(lastResortIds))
                        .expiresAtEpochMillis(expiresAtEpochMillis)
                        .build());
        return Optional.of(key);
    }

    @Override
    public Optional<DiscoverSnapshot> get(String key, long nowEpochMillis) {
        if (key == null) {
            return Optional.empty();
        }
        DiscoverSnapshot snapshot = snapshots.get(key);
        if (snapshot == null || snapshot.getExpiresAtEpochMillis() <= nowEpochMillis) {
            snapshots.remove(key);
            return Optional.empty();
        }
        return Optional.of(snapshot);
    }

    @Override
    public void purgeExpired(long nowEpochMillis) {
        snapshots
                .entrySet()
                .removeIf(entry -> entry.getValue().getExpiresAtEpochMillis() <= nowEpochMillis);
    }

    public int size() {
        return snapshots.size();
    }

    private static List<Long> copy(List<Long> ids) {
        if (ids == null) {
            return List.of();
        }
        return List.copyOf(ids);
    }
}
