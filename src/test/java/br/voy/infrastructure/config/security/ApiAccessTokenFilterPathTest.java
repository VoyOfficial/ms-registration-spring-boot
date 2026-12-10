package br.voy.infrastructure.config.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class ApiAccessTokenFilterPathTest {

    private ApiAccessTokenFilter filter;

    @BeforeEach
    void setUp() {
        filter =
                new ApiAccessTokenFilter(
                        true,
                        "test-api-access-token",
                        new ObjectMapper().registerModule(new JavaTimeModule()),
                        new StaticMessageSource());
    }

    @Test
    @DisplayName("Should reject a percent-encoded /v1 path when the servlet path is empty")
    void shouldRejectEncodedV1Path() throws Exception {
        MockHttpServletResponse response = dispatch("/%76%31/places");

        assertEquals(HttpStatus.UNAUTHORIZED.value(), response.getStatus());
    }

    @Test
    @DisplayName("Should reject a literal /v1 path when the servlet path is empty")
    void shouldRejectLiteralV1PathWhenServletPathIsEmpty() throws Exception {
        MockHttpServletResponse response = dispatch("/v1/places");

        assertEquals(HttpStatus.UNAUTHORIZED.value(), response.getStatus());
    }

    @Test
    @DisplayName("Should leave paths outside /v1 alone")
    void shouldIgnorePathsOutsideTheApi() throws Exception {
        AtomicBoolean continued = new AtomicBoolean(false);
        MockHttpServletRequest request = requestFor("/actuator/health");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(
                request, response, (servletRequest, servletResponse) -> continued.set(true));

        assertNotEquals(HttpStatus.UNAUTHORIZED.value(), response.getStatus());
        assertTrue(continued.get());
    }

    private MockHttpServletResponse dispatch(String uri) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(
                requestFor(uri),
                response,
                (servletRequest, servletResponse) -> {
                    throw new AssertionError("protected path must not reach the application");
                });
        return response;
    }

    private static MockHttpServletRequest requestFor(String uri) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("GET");
        request.setRequestURI(uri);
        request.setServletPath("");
        return request;
    }
}
