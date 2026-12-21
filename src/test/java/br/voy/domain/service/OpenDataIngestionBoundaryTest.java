package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class OpenDataIngestionBoundaryTest {

    @Test
    @DisplayName("Batch ingestion does not call Google, Tripadvisor or paid Foursquare")
    void batchIngestionDoesNotCallPaidApis() throws Exception {
        List<String> files =
                List.of(
                        "src/main/java/br/voy/domain/service/OpenDataIngestionService.java",
                        "src/main/java/br/voy/infrastructure/ingestion/OsmExtractAdapter.java",
                        "src/main/java/br/voy/infrastructure/ingestion/FsqOsPlacesAdapter.java",
                        "src/main/java/br/voy/infrastructure/ingestion/CadasturAdapter.java",
                        "src/main/java/br/voy/infrastructure/ingestion/FileOpenDataAdapter.java",
                        "src/main/java/br/voy/infrastructure/ingestion/OsmPbfConverter.java",
                        "src/main/java/br/voy/infrastructure/ingestion/FsqOsParquetConverter.java",
                        "src/main/java/br/voy/infrastructure/job/OpenDataSyncJob.java",
                        "src/main/java/br/voy/infrastructure/job/CadasturSyncJob.java",
                        "src/main/java/br/voy/infrastructure/job/EntityResolutionJob.java");
        for (String file : files) {
            String source = Files.readString(Path.of(file)).toLowerCase();
            assertFalse(source.contains("googleplaces"), file);
            assertFalse(source.contains("tripadvisorport"), file);
            assertFalse(source.contains("tripadvisorapiclient"), file);
            assertFalse(source.contains("scoreonly"), file);
            assertFalse(source.contains("foursquare.com"), file);
            assertFalse(source.contains("places.googleapis"), file);
        }
    }
}
