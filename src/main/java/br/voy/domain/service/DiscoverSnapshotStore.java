package br.voy.domain.service;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

@Component
public class DiscoverSnapshotStore {

    private final Map<String, Snapshot> snapshots = new ConcurrentHashMap<>();

    public String put(List<Long> placeIds, long expiresAtEpochMillis) {
        purge(System.currentTimeMillis());
        String key = UUID.randomUUID().toString();
        snapshots.put(key, new Snapshot(List.copyOf(placeIds), expiresAtEpochMillis));
        return key;
    }

    public List<Long> get(String key, long nowEpochMillis) {
        if (key == null) {
            return List.of();
        }
        Snapshot snapshot = snapshots.get(key);
        if (snapshot == null || snapshot.expiresAtEpochMillis <= nowEpochMillis) {
            snapshots.remove(key);
            return List.of();
        }
        return snapshot.placeIds;
    }

    private void purge(long nowEpochMillis) {
        snapshots
                .entrySet()
                .removeIf(entry -> entry.getValue().expiresAtEpochMillis <= nowEpochMillis);
    }

    private record Snapshot(List<Long> placeIds, long expiresAtEpochMillis) {}
}
