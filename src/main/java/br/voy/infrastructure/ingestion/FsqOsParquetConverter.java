package br.voy.infrastructure.ingestion;

import blue.strategic.parquet.Hydrator;
import blue.strategic.parquet.HydratorSupplier;
import blue.strategic.parquet.ParquetReader;
import br.voy.domain.entity.OpenPlaceRecord;
import br.voy.domain.entity.PlaceSource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.parquet.io.api.Binary;

final class FsqOsParquetConverter {

    private FsqOsParquetConverter() {}

    static List<OpenPlaceRecord> parse(byte[] payload, String location) {
        Path temp = null;
        try {
            temp = Files.createTempFile("fsq-os-", ".parquet");
            Files.write(temp, payload);
            return read(temp);
        } catch (IOException ex) {
            throw new IllegalStateException("open data file unreadable: " + location, ex);
        } finally {
            deleteQuietly(temp);
        }
    }

    private static List<OpenPlaceRecord> read(Path file) throws IOException {
        List<OpenPlaceRecord> records = new ArrayList<>();
        try (var rows =
                ParquetReader.streamContent(
                        file.toFile(), HydratorSupplier.constantly(rowHydrator()))) {
            rows.forEach(
                    row -> {
                        OpenPlaceRecord record = toRecord(row);
                        if (record != null) {
                            records.add(record);
                        }
                    });
        }
        return records;
    }

    private static Hydrator<Map<String, Object>, Map<String, Object>> rowHydrator() {
        return new Hydrator<Map<String, Object>, Map<String, Object>>() {
            @Override
            public Map<String, Object> start() {
                return new LinkedHashMap<>();
            }

            @Override
            public Map<String, Object> add(Map<String, Object> target, String field, Object value) {
                Object current = target.get(field);
                Object normalized = normalize(value);
                if (current == null) {
                    target.put(field, normalized);
                    return target;
                }
                if (current instanceof List) {
                    @SuppressWarnings("unchecked")
                    List<Object> values = (List<Object>) current;
                    values.add(normalized);
                    return target;
                }
                List<Object> values = new ArrayList<>();
                values.add(current);
                values.add(normalized);
                target.put(field, values);
                return target;
            }

            @Override
            public Map<String, Object> finish(Map<String, Object> target) {
                return target;
            }
        };
    }

    private static OpenPlaceRecord toRecord(Map<String, Object> row) {
        String externalId = firstText(row, "fsq_place_id", "fsq_id", "externalId");
        String name = firstText(row, "name");
        Double latitude = firstDouble(row, "latitude", "lat");
        Double longitude = firstDouble(row, "longitude", "lon", "lng");
        if (externalId == null
                || name == null
                || latitude == null
                || longitude == null
                || (latitude == 0d && longitude == 0d)) {
            return null;
        }
        return OpenPlaceRecord.builder()
                .externalId(externalId)
                .name(name)
                .latitude(latitude)
                .longitude(longitude)
                .category(category(row))
                .address(firstText(row, "address"))
                .source(PlaceSource.FSQ_OS)
                .chain(hasChain(row.get("chains")))
                .tripadvisorLocationId(
                        firstText(row, "tripadvisor_id", "tripadvisorLocationId", "tripadvisor"))
                .build();
    }

    private static String category(Map<String, Object> row) {
        String label = firstText(row, "fsq_category_labels", "category");
        return label == null ? "" : label;
    }

    private static boolean hasChain(Object chains) {
        if (chains == null) {
            return false;
        }
        if (chains instanceof List) {
            return !((List<?>) chains).isEmpty();
        }
        String text = stringify(chains);
        return text != null && !text.isBlank() && !"[]".equals(text);
    }

    private static String firstText(Map<String, Object> row, String... keys) {
        for (String key : keys) {
            Object value = row.get(key);
            if (value instanceof List) {
                List<?> values = (List<?>) value;
                if (!values.isEmpty()) {
                    String text = stringify(values.get(0));
                    if (text != null && !text.isBlank()) {
                        return text;
                    }
                }
                continue;
            }
            String text = stringify(value);
            if (text != null && !text.isBlank()) {
                return text;
            }
        }
        return null;
    }

    private static Double firstDouble(Map<String, Object> row, String... keys) {
        for (String key : keys) {
            Object value = row.get(key);
            if (value instanceof Number) {
                return ((Number) value).doubleValue();
            }
            String text = stringify(value);
            if (text != null && !text.isBlank()) {
                try {
                    return Double.parseDouble(text);
                } catch (NumberFormatException ex) {
                    return null;
                }
            }
        }
        return null;
    }

    private static Object normalize(Object value) {
        if (value instanceof Binary) {
            return ((Binary) value).toStringUsingUTF8();
        }
        return value;
    }

    private static String stringify(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Binary) {
            return ((Binary) value).toStringUsingUTF8();
        }
        return String.valueOf(value);
    }

    private static void deleteQuietly(Path temp) {
        if (temp == null) {
            return;
        }
        try {
            Files.deleteIfExists(temp);
        } catch (IOException ex) {
            temp.toFile().deleteOnExit();
        }
    }
}
