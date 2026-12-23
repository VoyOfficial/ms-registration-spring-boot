package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class IsLocalProvenanceTest {

    @Test
    @DisplayName("Only curation sets is_local to true")
    void onlyCurationProvesLocal() throws Exception {
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            files.filter(path -> path.toString().endsWith(".java"))
                    .forEach(
                            path -> {
                                try {
                                    String source = Files.readString(path);
                                    if (source.contains(".local(true)")
                                            || source.contains("setLocal(true)")
                                            || source.contains("setLocal(Boolean.TRUE)")
                                            || source.contains(
                                                    ".local(place.isLocal() || localProof)")) {
                                        assertTrue(
                                                path.toString().endsWith("CurationService.java"),
                                                path.toString());
                                    }
                                } catch (Exception ex) {
                                    throw new IllegalStateException(ex);
                                }
                            });
        }
        String migrations =
                Files.readString(
                        Path.of("src/main/resources/db/migration/V26__v2_place_provenance.sql"));
        assertFalse(migrations.toLowerCase().contains("is_local = true"));
        String curation =
                Files.readString(
                        Path.of("src/main/java/br/voy/domain/service/CurationService.java"));
        assertTrue(
                curation.contains(
                        "boolean localProof = \"LOCAL\".equalsIgnoreCase(storedVerdict)"));
        assertTrue(curation.contains(".local(place.isLocal() || localProof)"));
    }
}
