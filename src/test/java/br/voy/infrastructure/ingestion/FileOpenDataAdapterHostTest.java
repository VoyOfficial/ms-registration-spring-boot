package br.voy.infrastructure.ingestion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FileOpenDataAdapterHostTest {

    @Test
    @DisplayName("Remote open-data reads reject hosts outside the allowlist")
    void rejectsRemoteHostOutsideAllowlist() {
        OsmExtractAdapter adapter =
                new OsmExtractAdapter("https://example.invalid/places.json", "");

        assertThrows(IllegalStateException.class, adapter::readAll);
    }

    @Test
    @DisplayName("A local open-data file still reads when remote hosts are closed")
    void localFileStillReads() throws Exception {
        var file = java.nio.file.Files.createTempFile("places", ".json");
        java.nio.file.Files.writeString(file, "[]");
        OsmExtractAdapter adapter = new OsmExtractAdapter(file.toString(), "");

        assertEquals(List.of(), adapter.readAll());
        java.nio.file.Files.deleteIfExists(file);
    }
}
