package br.voy.domain.ports;

import br.voy.domain.entity.DiscoverSnapshot;
import java.util.List;
import java.util.Optional;

public interface DiscoverSnapshotPort {

    String put(List<Long> placeIds, long expiresAtEpochMillis);

    Optional<DiscoverSnapshot> get(String key, long nowEpochMillis);

    void purgeExpired(long nowEpochMillis);
}
