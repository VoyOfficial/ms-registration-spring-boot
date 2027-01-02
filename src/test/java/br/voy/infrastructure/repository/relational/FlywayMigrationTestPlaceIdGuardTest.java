package br.voy.infrastructure.repository.relational;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FlywayMigrationTestPlaceIdGuardTest {

    private static final Path MIGRATION_DIR = Path.of("src/main/resources/db/migration");
    private static final Pattern VERSION = Pattern.compile("^V(\\d+)__.*\\.sql$");
    private static final Pattern INSERT_STATEMENT = Pattern.compile("(?is)\\bINSERT\\b.*?(?:;|$)");
    private static final Pattern TEST_PLACE_ID =
            Pattern.compile("'[^']*Test[^']*'", Pattern.CASE_INSENSITIVE);

    @Test
    @DisplayName("Flyway files after V46 do not insert a google_place_id containing Test")
    void newMigrationsDoNotInsertTestPlaceIds() throws Exception {
        assertTrue(Files.isDirectory(MIGRATION_DIR));
        try (Stream<Path> files = Files.list(MIGRATION_DIR)) {
            files.filter(path -> path.getFileName().toString().endsWith(".sql"))
                    .forEach(this::assertNoTestInsert);
        }
        String cleanup =
                Files.readString(
                        MIGRATION_DIR.resolve("V47__remove_space_adventure_canela_test_place.sql"),
                        StandardCharsets.UTF_8);
        assertTrue(cleanup.contains("ChIJSpaceAdvCanelaTest01"));
        assertFalse(INSERT_STATEMENT.matcher(cleanup).find());
    }

    private void assertNoTestInsert(Path path) {
        try {
            Matcher version = VERSION.matcher(path.getFileName().toString());
            if (!version.matches() || Integer.parseInt(version.group(1)) <= 46) {
                return;
            }
            String sql = Files.readString(path, StandardCharsets.UTF_8);
            Matcher inserts = INSERT_STATEMENT.matcher(sql);
            while (inserts.find()) {
                Matcher ids = TEST_PLACE_ID.matcher(inserts.group());
                assertFalse(
                        ids.find(),
                        path.getFileName() + " inserts google_place_id containing Test");
            }
        } catch (Exception ex) {
            throw new IllegalStateException(path.toString(), ex);
        }
    }
}
