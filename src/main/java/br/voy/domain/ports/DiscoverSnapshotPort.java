package br.voy.domain.ports;

import br.voy.domain.entity.DiscoverSnapshot;
import java.util.List;
import java.util.Optional;

public interface DiscoverSnapshotPort {

    int MAX_SNAPSHOTS = 200;
    int MAX_IDS = 500;

    Optional<String> put(List<Long> placeIds, List<Long> lastResortIds, long expiresAtEpochMillis);

    Optional<DiscoverSnapshot> get(String key, long nowEpochMillis);

    void purgeExpired(long nowEpochMillis);
}
