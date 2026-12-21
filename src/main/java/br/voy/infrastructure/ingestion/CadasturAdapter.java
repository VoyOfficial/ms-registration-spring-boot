package br.voy.infrastructure.ingestion;

import br.voy.domain.entity.OpenPlaceRecord;
import br.voy.domain.entity.PlaceSource;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class CadasturAdapter extends FileOpenDataAdapter {

    public CadasturAdapter(@Value("${voy.opendata.cadastur.uri:}") String uri) {
        super(PlaceSource.CADASTUR, uri);
    }

    @Override
    protected List<OpenPlaceRecord> parse(byte[] payload) {
        String text = new String(payload, StandardCharsets.UTF_8).trim();
        if (text.startsWith("[") || text.startsWith("{")) {
            try {
                JsonNode root = mapper().readTree(payload);
                return parseSimplified(root);
            } catch (IOException ex) {
                throw new IllegalStateException("open data file unreadable: " + location(), ex);
            }
        }
        return parseCsv(text);
    }

    private List<OpenPlaceRecord> parseCsv(String text) {
        String[] lines = text.split("\\r?\\n");
        if (lines.length < 2) {
            return List.of();
        }
        Map<String, Integer> header = header(lines[0]);
        List<OpenPlaceRecord> records = new ArrayList<>();
        for (int i = 1; i < lines.length; i++) {
            if (lines[i].isBlank()) {
                continue;
            }
            String[] cells = lines[i].split(",", -1);
            String externalId = cell(cells, header, "id", "externalid", "codigo");
            String name = cell(cells, header, "nome", "name");
            String lat = cell(cells, header, "latitude", "lat");
            String lon = cell(cells, header, "longitude", "lon", "lng");
            if (externalId == null || name == null || lat == null || lon == null) {
                continue;
            }
            records.add(
                    OpenPlaceRecord.builder()
                            .externalId(externalId)
                            .name(name)
                            .latitude(Double.parseDouble(lat))
                            .longitude(Double.parseDouble(lon))
                            .category(orEmpty(cell(cells, header, "categoria", "category", "tipo")))
                            .address(cell(cells, header, "endereco", "address"))
                            .source(PlaceSource.CADASTUR)
                            .chain(false)
                            .build());
        }
        return records;
    }

    private static Map<String, Integer> header(String line) {
        Map<String, Integer> header = new HashMap<>();
        String[] cells = line.split(",", -1);
        for (int i = 0; i < cells.length; i++) {
            header.put(cells[i].trim().toLowerCase(Locale.ROOT), i);
        }
        return header;
    }

    private static String cell(String[] cells, Map<String, Integer> header, String... keys) {
        for (String key : keys) {
            Integer index = header.get(key);
            if (index != null && index < cells.length) {
                String value = cells[index].trim();
                if (!value.isEmpty()) {
                    return value;
                }
            }
        }
        return null;
    }

    private static String orEmpty(String value) {
        return value == null ? "" : value;
    }
}
