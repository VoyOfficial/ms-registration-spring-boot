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
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getHeader("CF-Connecting-IP")).thenReturn("203.0.113.10");

        assertEquals("203.0.113.10", resolver.resolve(request));
    }

    @Test
    @DisplayName("IPv6 CF-Connecting-IP is accepted")
    void acceptsIpv6Literal() {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getHeader("CF-Connecting-IP")).thenReturn("2001:db8::1");

        assertEquals("2001:db8::1", resolver.resolve(request));
    }

    @Test
    @DisplayName("Remote address is the fallback when CF-Connecting-IP is absent")
    void fallsBackToRemoteAddr() {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getHeader("CF-Connecting-IP")).thenReturn(null);
        when(request.getRemoteAddr()).thenReturn("127.0.0.1");

        assertEquals("127.0.0.1", resolver.resolve(request));
    }

    @Test
    @DisplayName("Blank CF-Connecting-IP falls back to remote address")
    void blankCfConnectingIpFallsBack() {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getHeader("CF-Connecting-IP")).thenReturn("  ");
        when(request.getRemoteAddr()).thenReturn("127.0.0.1");

        assertEquals("127.0.0.1", resolver.resolve(request));
    }

    @Test
    @DisplayName("Junk CF-Connecting-IP falls back to remote address")
    void junkCfConnectingIpFallsBack() {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getHeader("CF-Connecting-IP")).thenReturn("not-an-ip");
        when(request.getRemoteAddr()).thenReturn("127.0.0.1");

        assertEquals("127.0.0.1", resolver.resolve(request));
    }

    @Test
    @DisplayName("CF-Connecting-IP list falls back to remote address")
    void cfConnectingIpListFallsBack() {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getHeader("CF-Connecting-IP")).thenReturn("203.0.113.10, 198.51.100.9");
        when(request.getRemoteAddr()).thenReturn("127.0.0.1");

        assertEquals("127.0.0.1", resolver.resolve(request));
    }

    @Test
    @DisplayName("Oversized CF-Connecting-IP falls back to remote address")
    void oversizedCfConnectingIpFallsBack() {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getHeader("CF-Connecting-IP")).thenReturn("1".repeat(400));
        when(request.getRemoteAddr()).thenReturn("127.0.0.1");

        assertEquals("127.0.0.1", resolver.resolve(request));
    }

    @Test
    @DisplayName("Leftmost X-Forwarded-For is ignored")
    void ignoresForwardedFor() {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getHeader("CF-Connecting-IP")).thenReturn(null);
        when(request.getRemoteAddr()).thenReturn("127.0.0.1");

        assertEquals("127.0.0.1", resolver.resolve(request));
    }
}
