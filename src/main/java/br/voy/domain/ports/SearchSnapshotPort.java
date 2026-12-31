package br.voy.domain.ports;

import br.voy.domain.entity.SearchSnapshot;
import java.util.List;
import java.util.Optional;

public interface SearchSnapshotPort {

    int MAX_SNAPSHOTS = 200;

    Optional<String> put(List<Long> placeIds, long expiresAtEpochMillis);

    Optional<SearchSnapshot> get(String key, long nowEpochMillis);

    void purgeExpired(long nowEpochMillis);
}
