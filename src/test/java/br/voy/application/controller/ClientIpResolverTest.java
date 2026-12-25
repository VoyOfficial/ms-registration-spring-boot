package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import javax.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ClientIpResolverTest {

    private final ClientIpResolver resolver = new ClientIpResolver();

    @Test
    @DisplayName("CF-Connecting-IP is the client key when present")
    void prefersCfConnectingIp() {
        assertEquals("203.0.113.10", resolve("203.0.113.10", false));
    }

    @Test
    @DisplayName("IPv6 CF-Connecting-IP is accepted")
    void acceptsIpv6Literal() {
        assertEquals("2001:db8::1", resolve("2001:db8::1", false));
    }

    @Test
    @DisplayName("IPv4-mapped IPv6 CF-Connecting-IP is accepted")
    void acceptsIpv4MappedIpv6Literal() {
        assertEquals("::ffff:203.0.113.10", resolve("::ffff:203.0.113.10", false));
    }

    @Test
    @DisplayName("Invalid CF-Connecting-IP falls back to remote address")
    void invalidCfConnectingIpFallsBack() {
        assertEquals("127.0.0.1", resolve(null, true));
        assertEquals("127.0.0.1", resolve("  ", true));
        assertEquals("127.0.0.1", resolve("not-an-ip", true));
        assertEquals("127.0.0.1", resolve("203.0.113.10, 198.51.100.9", true));
        assertEquals("127.0.0.1", resolve("1".repeat(400), true));
    }

    @Test
    @DisplayName("Leftmost X-Forwarded-For is ignored")
    void ignoresForwardedFor() {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getHeader("CF-Connecting-IP")).thenReturn(null);
        when(request.getHeader("X-Forwarded-For")).thenReturn("203.0.113.10");
        when(request.getRemoteAddr()).thenReturn("127.0.0.1");

        assertEquals("127.0.0.1", resolver.resolve(request));
    }

    private String resolve(String cloudflareIp, boolean stubRemoteAddr) {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getHeader("CF-Connecting-IP")).thenReturn(cloudflareIp);
        if (stubRemoteAddr) {
            when(request.getRemoteAddr()).thenReturn("127.0.0.1");
        }
        return resolver.resolve(request);
    }
}
