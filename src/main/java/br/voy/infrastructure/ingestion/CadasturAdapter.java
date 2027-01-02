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

    public CadasturAdapter(String uri, String allowedHosts) {
        this(uri, allowedHosts, 33554432);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public CadasturAdapter(
            @Value("${voy.opendata.cadastur.uri:}") String uri,
            @Value("${voy.opendata.allowed-hosts:}") String allowedHosts,
            @Value("${voy.opendata.max-bytes:33554432}") int maxBytes) {
        super(PlaceSource.CADASTUR, uri, allowedHosts, maxBytes);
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
            String[] cells = splitCsv(lines[i]);
            String externalId = cell(cells, header, "id", "externalid", "codigo");
            String name = cell(cells, header, "nome", "name");
            String lat = cell(cells, header, "latitude", "lat");
            String lon = cell(cells, header, "longitude", "lon", "lng");
            if (externalId == null || name == null || lat == null || lon == null) {
                continue;
            }
            Double latitude = parseCoordinate(lat);
            Double longitude = parseCoordinate(lon);
            if (!usableCoordinates(latitude, longitude)) {
                continue;
            }
            records.add(
                    OpenPlaceRecord.builder()
                            .externalId(externalId)
                            .name(name)
                            .latitude(latitude)
                            .longitude(longitude)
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
        String[] cells = splitCsv(line);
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

    private static Double parseCoordinate(String raw) {
        try {
            return Double.parseDouble(raw);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    static String[] splitCsv(String line) {
        List<String> cells = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (quoted) {
                if (ch == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        current.append('"');
                        i++;
                    } else {
                        quoted = false;
                    }
                } else {
                    current.append(ch);
                }
            } else if (ch == '"') {
                quoted = true;
            } else if (ch == ',') {
                cells.add(current.toString());
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }
        cells.add(current.toString());
        return cells.toArray(String[]::new);
    }
}
