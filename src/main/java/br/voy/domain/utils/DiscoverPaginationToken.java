package br.voy.domain.utils;

import br.voy.domain.exception.InvalidDiscoverPaginationTokenException;
import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.PropertyAccessor;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

public final class DiscoverPaginationToken {

    static final int VERSION = 2;

    private static final ObjectMapper JSON = new ObjectMapper();

    static {
        JSON.setVisibility(PropertyAccessor.ALL, JsonAutoDetect.Visibility.NONE);
        JSON.setVisibility(PropertyAccessor.FIELD, JsonAutoDetect.Visibility.ANY);
        JSON.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    }

    private DiscoverPaginationToken() {}

    public record State(
            NearbyPaginationToken.QueryBinding binding,
            int offset,
            String snapshotKey,
            long expiresAtEpochMillis) {}

    public static String encode(State state) {
        Payload payload = new Payload();
        payload.version = VERSION;
        payload.latitudeE4 = state.binding().latitudeE4();
        payload.longitudeE4 = state.binding().longitudeE4();
        payload.radiusMeters = state.binding().radiusMeters();
        payload.placeType = state.binding().placeType();
        payload.offset = state.offset();
        payload.snapshotKey = state.snapshotKey();
        payload.expiresAtEpochMillis = state.expiresAtEpochMillis();
        try {
            String json = JSON.writeValueAsString(payload);
            String signature = PaginationTokenEncoder.mac(json);
            return base64(json.getBytes(StandardCharsets.UTF_8)) + "." + signature;
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to encode discover pagination token", ex);
        }
    }

    public static State decode(String token, long nowEpochMillis) {
        if (token == null || token.isBlank()) {
            throw new InvalidDiscoverPaginationTokenException("blank");
        }
        int separator = token.indexOf('.');
        if (separator <= 0 || separator == token.length() - 1) {
            throw new InvalidDiscoverPaginationTokenException("malformed");
        }
        String encodedPayload = token.substring(0, separator);
        String signature = token.substring(separator + 1);
        String json;
        try {
            json =
                    new String(
                            Base64.getUrlDecoder().decode(encodedPayload), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ex) {
            throw new InvalidDiscoverPaginationTokenException("malformed");
        }
        if (!PaginationTokenEncoder.macMatches(json, signature)) {
            throw new InvalidDiscoverPaginationTokenException("checksum mismatch");
        }
        Payload payload;
        try {
            payload = JSON.readValue(json, Payload.class);
        } catch (Exception ex) {
            throw new InvalidDiscoverPaginationTokenException("malformed");
        }
        if (payload.version != VERSION) {
            throw new InvalidDiscoverPaginationTokenException("unsupported version");
        }
        if (payload.expiresAtEpochMillis <= nowEpochMillis) {
            throw new InvalidDiscoverPaginationTokenException("expired");
        }
        if (payload.snapshotKey == null || payload.snapshotKey.isBlank()) {
            throw new InvalidDiscoverPaginationTokenException("missing snapshot");
        }
        return new State(
                new NearbyPaginationToken.QueryBinding(
                        payload.latitudeE4,
                        payload.longitudeE4,
                        payload.radiusMeters,
                        payload.placeType == null ? "" : payload.placeType),
                payload.offset,
                payload.snapshotKey,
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
        int offset;
        String snapshotKey;
        long expiresAtEpochMillis;
    }
}
