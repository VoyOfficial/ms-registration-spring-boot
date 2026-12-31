package br.voy.domain.service;

import java.text.Normalizer;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class PlaceSearchFilterMapper {

    private static final Map<String, String> LABEL_TO_GOOGLE_TYPE =
            Map.of(
                    "Restaurantes", "restaurant",
                    "Cafeteiras", "cafe",
                    "Hotéis", "lodging",
                    "Vida noturna", "night_club",
                    "Lazer", "park",
                    "Esporte", "gym",
                    "Entretenimento", "tourist_attraction");

    private static final Map<String, String> QUERY_TO_GOOGLE_TYPE =
            Map.ofEntries(
                    Map.entry("restaurante", "restaurant"),
                    Map.entry("restaurantes", "restaurant"),
                    Map.entry("restaurant", "restaurant"),
                    Map.entry("cafe", "cafe"),
                    Map.entry("cafeteria", "cafe"),
                    Map.entry("cafeteira", "cafe"),
                    Map.entry("hotel", "lodging"),
                    Map.entry("hoteis", "lodging"),
                    Map.entry("bar", "bar"),
                    Map.entry("vida noturna", "night_club"),
                    Map.entry("parque", "park"),
                    Map.entry("lazer", "park"),
                    Map.entry("academia", "gym"),
                    Map.entry("esporte", "gym"),
                    Map.entry("museu", "museum"),
                    Map.entry("atracao", "tourist_attraction"),
                    Map.entry("entretenimento", "tourist_attraction"));

    private PlaceSearchFilterMapper() {}

    public static Set<String> queryGoogleTypes(String place) {
        if (place == null || place.isBlank()) {
            return Collections.emptySet();
        }
        String mapped = QUERY_TO_GOOGLE_TYPE.get(normalizeQuery(place));
        if (mapped == null) {
            return Collections.emptySet();
        }
        return Set.of(mapped);
    }

    private static String normalizeQuery(String place) {
        String decomposed = Normalizer.normalize(place.trim(), Normalizer.Form.NFD);
        String withoutMarks = decomposed.replaceAll("\\p{M}+", "");
        return withoutMarks.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    public static Set<String> toGoogleTypes(List<String> filterLabels) {
        if (filterLabels == null || filterLabels.isEmpty()) {
            return Collections.emptySet();
        }
        Set<String> googleTypes = new LinkedHashSet<>();
        for (String label : filterLabels) {
            if (label == null || label.isBlank()) {
                continue;
            }
            String mapped = LABEL_TO_GOOGLE_TYPE.get(label.trim());
            if (mapped != null) {
                googleTypes.add(mapped);
            }
        }
        return googleTypes;
    }
}
