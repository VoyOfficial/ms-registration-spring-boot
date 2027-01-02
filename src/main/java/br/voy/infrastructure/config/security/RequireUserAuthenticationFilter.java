package br.voy.infrastructure.config.security;

import br.voy.domain.exception.StandardError;
import br.voy.domain.exception.UnauthenticatedException;
import br.voy.domain.ports.CurrentUserPort;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashMap;
import java.util.Locale;
import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.PathContainer;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ServletRequestPathUtils;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

public class RequireUserAuthenticationFilter extends OncePerRequestFilter {

    private static final PathPatternParser PARSER = new PathPatternParser();

    private static final PathPattern ADMIN_CURATORS = PARSER.parse("/v1/admin/curators");

    private static final PathPattern CURATOR_PLACES = PARSER.parse("/v1/curators/places");

    private static final PathPattern TRIPADVISOR_MAPPING =
            PARSER.parse("/v1/curators/places/{placeId}/tripadvisor-mapping");

    private static final PathPattern DEDUP_RESOLVE =
            PARSER.parse("/v1/admin/places/dedup/{id}/resolve");

    private final CurrentUserPort currentUserPort;
    private final ObjectMapper objectMapper;
    private final MessageSource messageSource;

    public RequireUserAuthenticationFilter(
            CurrentUserPort currentUserPort,
            ObjectMapper objectMapper,
            MessageSource messageSource) {
        this.currentUserPort = currentUserPort;
        this.objectMapper = objectMapper;
        this.messageSource = messageSource;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !requiresAuthenticatedUser(request);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        if (currentUserPort.getCurrentUserId() == null) {
            writeUnauthorized(request, response);
            return;
        }
        filterChain.doFilter(request, response);
    }

    private boolean requiresAuthenticatedUser(HttpServletRequest request) {
        if (!ServletRequestPathUtils.hasParsedRequestPath(request)) {
            ServletRequestPathUtils.parseAndCache(request);
        }
        PathContainer path =
                ServletRequestPathUtils.getParsedRequestPath(request).pathWithinApplication();
        String method = request.getMethod();
        if ("POST".equals(method) && ADMIN_CURATORS.matches(path)) {
            return true;
        }
        if (("POST".equals(method) || "GET".equals(method)) && CURATOR_PLACES.matches(path)) {
            return true;
        }
        if ("PUT".equals(method) && TRIPADVISOR_MAPPING.matches(path)) {
            return true;
        }
        return "POST".equals(method) && DEDUP_RESOLVE.matches(path);
    }

    private void writeUnauthorized(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        HttpStatus status = HttpStatus.UNAUTHORIZED;
        String message =
                messageSource.getMessage(
                        UnauthenticatedException.MESSAGE_KEY,
                        null,
                        UnauthenticatedException.MESSAGE_KEY,
                        Locale.getDefault());
        StandardError body =
                StandardError.builder()
                        .timestamp(Instant.now())
                        .status(status.value())
                        .error(status.getReasonPhrase())
                        .message(message)
                        .path(request.getRequestURI())
                        .errors(new HashMap<>())
                        .build();
        response.setStatus(status.value());
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(), body);
    }
}
