package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DomainLaunchAreaNamingTest {

    @Test
    @DisplayName("Domain production code does not name the launch area")
    void domainDoesNotNameTheLaunchArea() throws Exception {
        try (Stream<Path> files = Files.walk(Path.of("src/main/java/br/voy/domain"))) {
            files.filter(path -> path.toString().endsWith(".java"))
                    .forEach(
                            path -> {
                                try {
                                    String source = Files.readString(path).toLowerCase(Locale.ROOT);
                                    assertFalse(source.contains("gramado"), path.toString());
                                    assertFalse(source.contains("canela"), path.toString());
                                } catch (Exception ex) {
                                    throw new IllegalStateException(path.toString(), ex);
                                }
                            });
        }
    }
}
