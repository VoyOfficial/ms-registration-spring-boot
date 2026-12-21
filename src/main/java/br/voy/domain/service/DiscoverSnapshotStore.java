package br.voy.domain.service;

import br.voy.domain.entity.DiscoverSnapshot;
import br.voy.domain.ports.DiscoverSnapshotPort;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class DiscoverSnapshotStore implements DiscoverSnapshotPort {

    static final int MAX_SNAPSHOTS = 200;
    static final int MAX_IDS = 500;

    private final Map<String, DiscoverSnapshot> snapshots = new ConcurrentHashMap<>();

    @Override
    public String put(List<Long> placeIds, long expiresAtEpochMillis) {
        purgeExpired(System.currentTimeMillis());
        enforceCap();
        String key = UUID.randomUUID().toString();
        List<Long> capped =
                placeIds == null
                        ? List.of()
                        : List.copyOf(placeIds.subList(0, Math.min(placeIds.size(), MAX_IDS)));
        snapshots.put(
                key,
                DiscoverSnapshot.builder()
                        .id(key)
                        .placeIds(capped)
                        .expiresAtEpochMillis(expiresAtEpochMillis)
                        .build());
        return key;
    }

    @Override
    public Optional<DiscoverSnapshot> get(String key, long nowEpochMillis) {
        if (key == null) {
            return Optional.empty();
        }
        DiscoverSnapshot snapshot = snapshots.get(key);
        if (snapshot == null) {
            return Optional.empty();
        }
        if (snapshot.getExpiresAtEpochMillis() <= nowEpochMillis) {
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

    int size() {
        return snapshots.size();
    }

    private void enforceCap() {
        while (snapshots.size() >= MAX_SNAPSHOTS) {
            String oldest = null;
            long oldestExpiry = Long.MAX_VALUE;
            for (DiscoverSnapshot snapshot : snapshots.values()) {
                if (snapshot.getExpiresAtEpochMillis() < oldestExpiry) {
                    oldestExpiry = snapshot.getExpiresAtEpochMillis();
                    oldest = snapshot.getId();
                }
            }
            if (oldest == null) {
                return;
            }
            snapshots.remove(oldest);
        }
    }
}
