package br.voy.infrastructure.config.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.domain.ports.CurrentUserPort;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RequireUserAuthenticationFilterTest {

    private RequireUserAuthenticationFilter filter;
    private StubCurrentUser currentUser;

    @BeforeEach
    void setUp() {
        currentUser = new StubCurrentUser();
        StaticMessageSource messages = new StaticMessageSource();
        messages.addMessage(
                "error.auth.unauthenticated", Locale.getDefault(), "Missing or invalid user token");
        filter =
                new RequireUserAuthenticationFilter(
                        currentUser,
                        new ObjectMapper().registerModule(new JavaTimeModule()),
                        messages);
    }

    @Test
    @DisplayName("Must reject a protected path when no user is authenticated")
    void mustRejectProtectedPathWithoutUser() throws Exception {
        MockHttpServletResponse response = dispatch("POST", "/v1/admin/curators");

        assertEquals(HttpStatus.UNAUTHORIZED.value(), response.getStatus());
        assertTrue(response.getContentAsString().contains("Missing or invalid user token"));
    }

    @Test
    @DisplayName("Must reject a percent-encoded protected path when the servlet path is empty")
    void mustRejectEncodedProtectedPath() throws Exception {
        MockHttpServletResponse response = dispatch("POST", "/%76%31/admin/curators");

        assertEquals(HttpStatus.UNAUTHORIZED.value(), response.getStatus());
    }

    @Test
    @DisplayName("Must reject a protected path under the application context path")
    void mustRejectProtectedPathUnderContextPath() throws Exception {
        MockHttpServletRequest request = requestFor("POST", "/api/registration/v1/curators/places");
        request.setContextPath("/api/registration");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(
                request,
                response,
                (servletRequest, servletResponse) -> {
                    throw new AssertionError("protected path must not reach the application");
                });

        assertEquals(HttpStatus.UNAUTHORIZED.value(), response.getStatus());
    }

    @Test
    @DisplayName("Don't should gate public login and signup paths")
    void dontShouldGatePublicAuthPaths() throws Exception {
        AtomicBoolean continued = new AtomicBoolean(false);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(
                requestFor("POST", "/v1/auth/login"),
                response,
                (servletRequest, servletResponse) -> continued.set(true));

        assertTrue(continued.get());
        continued.set(false);
        filter.doFilter(
                requestFor("POST", "/v1/users"),
                response,
                (servletRequest, servletResponse) -> continued.set(true));
        assertTrue(continued.get());
    }

    @Test
    @DisplayName("Don't should gate nearby reads")
    void dontShouldGateNearbyReads() throws Exception {
        AtomicBoolean continued = new AtomicBoolean(false);

        filter.doFilter(
                requestFor("GET", "/v1/places"),
                new MockHttpServletResponse(),
                (servletRequest, servletResponse) -> continued.set(true));

        assertTrue(continued.get());
    }

    @Test
    @DisplayName("Must continue a protected path when a user is authenticated")
    void mustContinueWhenUserIsAuthenticated() throws Exception {
        currentUser.userId = 7L;
        AtomicBoolean continued = new AtomicBoolean(false);

        filter.doFilter(
                requestFor("POST", "/v1/admin/curators"),
                new MockHttpServletResponse(),
                (servletRequest, servletResponse) -> continued.set(true));

        assertTrue(continued.get());
    }

    private MockHttpServletResponse dispatch(String method, String uri) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(
                requestFor(method, uri),
                response,
                (servletRequest, servletResponse) -> {
                    throw new AssertionError("protected path must not reach the application");
                });
        return response;
    }

    private static MockHttpServletRequest requestFor(String method, String uri) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod(method);
        request.setRequestURI(uri);
        request.setServletPath("");
        return request;
    }

    private static final class StubCurrentUser implements CurrentUserPort {

        private Long userId;

        @Override
        public Long getCurrentUserId() {
            return userId;
        }
    }
}
