package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.testsupport.DiscoverSnapshotStore;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DiscoverSnapshotStoreTest {

    @Test
    @DisplayName("A missing snapshot key is a miss")
    void missReturnsEmpty() {
        DiscoverSnapshotStore store = new DiscoverSnapshotStore();
        assertTrue(store.get("missing", System.currentTimeMillis()).isEmpty());
    }

    @Test
    @DisplayName("An expired snapshot is rejected and purged")
    void expiryAndPurge() {
        DiscoverSnapshotStore store = new DiscoverSnapshotStore();
        String key = store.put(List.of(1L, 2L), List.of(), 10L).orElseThrow();
        assertTrue(store.get(key, 11L).isEmpty());
        store.put(List.of(3L), List.of(), 5L);
        store.purgeExpired(6L);
        assertEquals(0, store.size());
    }
}
