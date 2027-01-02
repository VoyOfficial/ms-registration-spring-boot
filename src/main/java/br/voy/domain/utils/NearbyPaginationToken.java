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

/**
 * Opaque cursor for {@code GET /v1/places}. The payload is JSON so a Google {@code next_page_token}
 * may contain ':'. The token is bound to a rounded search, expires, and does not accumulate every
 * place already shown.
 */
public final class NearbyPaginationToken {

    public static final int COORDINATE_SCALE = 10_000;

    static final int VERSION = 2;

    static final int LOCAL_RANKING_VERSION = 3;

    private static final ObjectMapper JSON = new ObjectMapper();

    static {
        JSON.setVisibility(PropertyAccessor.ALL, JsonAutoDetect.Visibility.NONE);
        JSON.setVisibility(PropertyAccessor.FIELD, JsonAutoDetect.Visibility.ANY);
        JSON.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    }

    private NearbyPaginationToken() {}

    public record QueryBinding(
            int latitudeE4, int longitudeE4, int radiusMeters, String placeType) {}

    public record Cursor(long distanceCm, Long placeId, String googlePlaceId) {}

    public record State(
            QueryBinding binding,
            long snapshotMaxId,
            Cursor cursor,
            List<String> pendingGooglePlaceIds,
            String googleNextPageToken,
            boolean googleExhausted,
            long expiresAtEpochMillis) {}

    public static int scaleCoordinate(double value) {
        return (int) Math.round(value * COORDINATE_SCALE);
    }

    public static double unscaleCoordinate(int scaled) {
        return scaled / (double) COORDINATE_SCALE;
    }

    public static String normalizePlaceType(String placeType) {
        if (placeType == null || placeType.isBlank()) {
            return "";
        }
        return placeType.trim().toLowerCase(Locale.ROOT);
    }

    public static QueryBinding bindingOf(
            double latitude, double longitude, int radiusMeters, String placeType) {
        return new QueryBinding(
                scaleCoordinate(latitude),
                scaleCoordinate(longitude),
                radiusMeters,
                normalizePlaceType(placeType));
    }

    public static String encode(State state) {
        return encode(state, false);
    }

    public static String encode(State state, boolean localRanking) {
        Payload payload = new Payload();
        payload.version = localRanking ? LOCAL_RANKING_VERSION : VERSION;
        payload.latitudeE4 = state.binding().latitudeE4();
        payload.longitudeE4 = state.binding().longitudeE4();
        payload.radiusMeters = state.binding().radiusMeters();
        payload.placeType = state.binding().placeType();
        payload.snapshotMaxId = state.snapshotMaxId();
        if (state.cursor() != null) {
            payload.distanceCm = state.cursor().distanceCm();
            payload.placeId = state.cursor().placeId();
            payload.googlePlaceId = state.cursor().googlePlaceId();
        }
        payload.pendingGooglePlaceIds =
                state.pendingGooglePlaceIds() == null ? List.of() : state.pendingGooglePlaceIds();
        payload.googleNextPageToken = state.googleNextPageToken();
        payload.googleExhausted = state.googleExhausted();
        payload.expiresAtEpochMillis = state.expiresAtEpochMillis();
        try {
            String json = JSON.writeValueAsString(payload);
            String signature = PaginationTokenEncoder.mac(json);
            return base64(json.getBytes(StandardCharsets.UTF_8)) + "." + signature;
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to encode nearby pagination token", ex);
        }
    }

    public static State decode(String token, long nowEpochMillis) {
        return decode(token, nowEpochMillis, false);
    }

    public static State decode(String token, long nowEpochMillis, boolean localRanking) {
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
        int expectedVersion = localRanking ? LOCAL_RANKING_VERSION : VERSION;
        if (payload.version != expectedVersion) {
            throw new InvalidPaginationTokenException("unsupported version");
        }
        if (payload.expiresAtEpochMillis <= nowEpochMillis) {
            throw new InvalidPaginationTokenException("expired");
        }
        Cursor cursor = null;
        if (payload.distanceCm != null
                || payload.placeId != null
                || (payload.googlePlaceId != null && !payload.googlePlaceId.isBlank())) {
            long distanceCm = payload.distanceCm == null ? 0L : payload.distanceCm;
            cursor = new Cursor(distanceCm, payload.placeId, payload.googlePlaceId);
        }
        List<String> pending =
                payload.pendingGooglePlaceIds == null
                        ? List.of()
                        : List.copyOf(payload.pendingGooglePlaceIds);
        String googleToken =
                payload.googleNextPageToken == null || payload.googleNextPageToken.isBlank()
                        ? null
                        : payload.googleNextPageToken;
        return new State(
                new QueryBinding(
                        payload.latitudeE4,
                        payload.longitudeE4,
                        payload.radiusMeters,
                        payload.placeType == null ? "" : payload.placeType),
                payload.snapshotMaxId,
                cursor,
                pending,
                googleToken,
                payload.googleExhausted,
                payload.expiresAtEpochMillis);
    }

    private static String base64(byte[] value) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private static final class Payload {
        int version;
        int latitudeE4;
        int longitudeE4;
        int radiusMeters;
        String placeType;
        long snapshotMaxId;
        Long distanceCm;
        Long placeId;
        String googlePlaceId;
        List<String> pendingGooglePlaceIds = new ArrayList<>();
        String googleNextPageToken;
        boolean googleExhausted;
        long expiresAtEpochMillis;
    }
}
