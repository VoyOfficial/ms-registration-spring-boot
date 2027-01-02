package br.voy.infrastructure.ingestion;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Files;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FileOpenDataAdapterMaxBytesTest {

    @Test
    @DisplayName("Payload above max-bytes fails that source")
    void payloadAboveMaxBytesFails() throws Exception {
        var file = Files.createTempFile("opendata-max-", ".json");
        Files.writeString(
                file,
                "[{\"externalId\":\"1\",\"name\":\"Too Big\",\"latitude\":-29.3,\"longitude\":-50.8}]");
        OsmExtractAdapter adapter = new OsmExtractAdapter(file.toString(), "", false, null, 8);

        assertThrows(IllegalStateException.class, adapter::readAll);
        Files.deleteIfExists(file);
    }
}
