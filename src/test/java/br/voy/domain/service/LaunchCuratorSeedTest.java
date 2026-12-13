package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LaunchCuratorSeedTest {

    @Test
    @DisplayName("Launch seed lists between 5 and 10 curator ids and no emails")
    void seedHasFiveToTenCurators() throws Exception {
        List<Long> ids =
                new CurationService()
                        .launchCuratorUserIds(
                                Files.readAllLines(
                                        Path.of(
                                                "src/main/resources/curators/launch-curators.txt")));

        assertTrue(ids.size() >= 5 && ids.size() <= 10);
        assertEquals(8, ids.size());
        String raw = Files.readString(Path.of("src/main/resources/curators/launch-curators.txt"));
        assertTrue(!raw.contains("@"));
    }
}
