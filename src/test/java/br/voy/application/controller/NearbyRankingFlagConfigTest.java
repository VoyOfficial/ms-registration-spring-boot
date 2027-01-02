package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class NearbyRankingFlagConfigTest {

    @Test
    @DisplayName("Production yaml defaults nearby ranking on and reads the kill-switch env")
    void mainYamlDefaultsNearbyRankingOn() throws Exception {
        String yaml =
                Files.readString(
                        Path.of("src/main/resources/application.yaml"), StandardCharsets.UTF_8);
        assertTrue(yaml.contains("nearby-enabled: ${VOY_PLACES_V2_NEARBY_ENABLED:true}"));
    }

    @Test
    @DisplayName("Test yaml keeps nearby ranking off")
    void testYamlKeepsNearbyRankingOff() throws Exception {
        String yaml =
                Files.readString(
                        Path.of("src/test/resources/application.yaml"), StandardCharsets.UTF_8);
        assertTrue(yaml.contains("nearby-enabled: false"));
    }
}
