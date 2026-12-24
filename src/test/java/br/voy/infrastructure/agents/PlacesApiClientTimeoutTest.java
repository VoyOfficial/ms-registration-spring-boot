package br.voy.infrastructure.agents;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.maps.GeoApiContext;
import java.lang.reflect.Field;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PlacesApiClientTimeoutTest {

    @Test
    @DisplayName("V1 keeps 5s/10s and one retry while the V2 fallback uses 2s/3s and no retry")
    void v1AndFallbackContextsUseSeparateTimeouts() throws Exception {
        PlacesApiClient client = new PlacesApiClient("test-key");
        try {
            assertContext(field(client, "context"), 5_000, 10_000, 1);
            assertContext(field(client, "fallbackContext"), 2_000, 3_000, 0);
        } finally {
            client.shutdown();
        }
    }

    private static void assertContext(
            Object context, int connectTimeoutMs, int readTimeoutMs, int maxRetries)
            throws Exception {
        GeoApiContext geo = (GeoApiContext) context;
        assertEquals(maxRetries, field(geo, "maxRetries"));
        Object handler = field(geo, "requestHandler");
        Object http = field(handler, "client");
        assertEquals(connectTimeoutMs, field(http, "connectTimeoutMillis"));
        assertEquals(readTimeoutMs, field(http, "readTimeoutMillis"));
    }

    private static Object field(Object target, String name) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target);
    }
}
