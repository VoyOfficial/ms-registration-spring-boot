package br.voy.domain.utils;

import br.voy.domain.exception.InvalidPaginationTokenException;
import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.PropertyAccessor;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;

public final class SearchPaginationToken {

    static final int VERSION = 1;

    private static final ObjectMapper JSON = new ObjectMapper();

    static {
        JSON.setVisibility(PropertyAccessor.ALL, JsonAutoDetect.Visibility.NONE);
        JSON.setVisibility(PropertyAccessor.FIELD, JsonAutoDetect.Visibility.ANY);
        JSON.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    }

    private SearchPaginationToken() {}

    public record QueryBinding(
            String place, int latitudeE4, int longitudeE4, String types, String ordination) {}

    public record State(
            QueryBinding binding, int offset, String snapshotKey, long expiresAtEpochMillis) {}

    public static QueryBinding bindingOf(
            String place,
            double latitude,
            double longitude,
            List<String> types,
            String ordination) {
        return new QueryBinding(
                normalizePlace(place),
                NearbyPaginationToken.scaleCoordinate(latitude),
                NearbyPaginationToken.scaleCoordinate(longitude),
                normalizeTypes(types),
                ordination == null ? "" : ordination.trim());
    }

    public static String encode(State state) {
        Payload payload = new Payload();
        payload.version = VERSION;
        payload.place = state.binding().place();
        payload.latitudeE4 = state.binding().latitudeE4();
        payload.longitudeE4 = state.binding().longitudeE4();
        payload.types = state.binding().types();
        payload.ordination = state.binding().ordination();
        payload.offset = state.offset();
        payload.snapshotKey = state.snapshotKey();
        payload.expiresAtEpochMillis = state.expiresAtEpochMillis();
        try {
            String json = JSON.writeValueAsString(payload);
            String signature = PaginationTokenEncoder.mac(json);
            return base64(json.getBytes(StandardCharsets.UTF_8)) + "." + signature;
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to encode search pagination token", ex);
        }
    }

    public static State decode(String token, long nowEpochMillis) {
        if (token == null || token.isBlank()) {
            throw new InvalidPaginationTokenException("blank");
        }
        int separator = token.indexOf('.');
        if (separator <= 0 || separator == token.length() - 1) {
            throw new InvalidPaginationTokenException("malformed");
        }
        String encodedPayload = token.substring(0, separator);
        String signature = token.substring(separator + 1);
        String json;
        try {
            json =
                    new String(
                            Base64.getUrlDecoder().decode(encodedPayload), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ex) {
            throw new InvalidPaginationTokenException("malformed");
        }
        if (!PaginationTokenEncoder.macMatches(json, signature)) {
            throw new InvalidPaginationTokenException("checksum mismatch");
        }
        Payload payload;
        try {
            payload = JSON.readValue(json, Payload.class);
        } catch (Exception ex) {
            throw new InvalidPaginationTokenException("malformed");
        }
        if (payload.version != VERSION) {
            throw new InvalidPaginationTokenException("unsupported version");
        }
        if (payload.expiresAtEpochMillis <= nowEpochMillis) {
            throw new InvalidPaginationTokenException("expired");
        }
        if (payload.snapshotKey == null || payload.snapshotKey.isBlank()) {
            throw new InvalidPaginationTokenException("missing snapshot");
        }
        if (payload.offset < 0) {
            throw new InvalidPaginationTokenException("malformed");
        }
        return new State(
                new QueryBinding(
                        payload.place == null ? "" : payload.place,
                        payload.latitudeE4,
                        payload.longitudeE4,
                        payload.types == null ? "" : payload.types,
                        payload.ordination == null ? "" : payload.ordination),
                payload.offset,
                payload.snapshotKey,
                payload.expiresAtEpochMillis);
    }

    private static String normalizePlace(String place) {
        return place == null ? "" : place.trim();
    }

    private static String normalizeTypes(List<String> types) {
        if (types == null || types.isEmpty()) {
            return "";
        }
        List<String> normalized = new ArrayList<>();
        for (String type : types) {
            if (type == null || type.isBlank()) {
                continue;
            }
            normalized.add(type.trim().toLowerCase(Locale.ROOT));
        }
        normalized.sort(String::compareTo);
        return String.join(",", normalized);
    }

    private static String base64(byte[] value) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private static final class Payload {
        int version;
        String place;
        int latitudeE4;
        int longitudeE4;
        String types;
        String ordination;
        int offset;
        String snapshotKey;
        long expiresAtEpochMillis;
    }
}
