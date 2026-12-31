package br.voy.application.advice;

import br.voy.application.controller.response.DefaultResponse;
import br.voy.domain.exception.CityDifferentPlaceRecommendationException;
import br.voy.domain.exception.CuratorPlaceDuplicateException;
import br.voy.domain.exception.CuratorPlaceSourceInvalidException;
import br.voy.domain.exception.DedupAlreadyResolvedException;
import br.voy.domain.exception.DedupCandidateNotFoundException;
import br.voy.domain.exception.DedupDecisionInvalidException;
import br.voy.domain.exception.DestinationMissingException;
import br.voy.domain.exception.DiscoverSnapshotUnavailableException;
import br.voy.domain.exception.EmailAlreadyExistsException;
import br.voy.domain.exception.ForbiddenException;
import br.voy.domain.exception.InvalidCredentialsException;
import br.voy.domain.exception.InvalidDiscoverPaginationTokenException;
import br.voy.domain.exception.InvalidDiscoverRadiusException;
import br.voy.domain.exception.InvalidUserException;
import br.voy.domain.exception.JobAlreadyRunningException;
import br.voy.domain.exception.JobRunMissingException;
import br.voy.domain.exception.JobUnknownException;
import br.voy.domain.exception.PlaceAlreadyExistsException;
import br.voy.domain.exception.PlaceMissingException;
import br.voy.domain.exception.PlacePageSizeExceededException;
import br.voy.domain.exception.PlacePersistenceConflictException;
import br.voy.domain.exception.PlaceSearchRangeExceededException;
import br.voy.domain.exception.RecommendedPlacesNotFoundException;
import br.voy.domain.exception.SponsorshipNotEligibleException;
import br.voy.domain.exception.StandardError;
import br.voy.domain.exception.TooManyLoginAttemptsException;
import br.voy.domain.exception.TooManySignupAttemptsException;
import br.voy.domain.exception.TripadvisorMappingPlaceNotFoundException;
import br.voy.domain.exception.UnauthenticatedException;
import br.voy.domain.exception.UserNotFoundException;
import br.voy.domain.exception.WeakPasswordException;
import br.voy.domain.exception.googlePlaces.NearbyPlaceInvalidRequestApiClientException;
import br.voy.domain.exception.googlePlaces.NearbyPlacesZeroResultsApiClientException;
import br.voy.domain.exception.googlePlaces.OverQueryLimitApiClientException;
import br.voy.domain.exception.googlePlaces.PlaceDetailsInvalidRequestApiClientException;
import br.voy.domain.exception.googlePlaces.PlaceDetailsNotFoundApiClientException;
import br.voy.domain.exception.googlePlaces.PlaceDetailsZeroResultsApiClientException;
import br.voy.domain.exception.googlePlaces.PlacesApiClientException;
import br.voy.domain.exception.googlePlaces.RequestDeniedApiClientException;
import br.voy.domain.exception.googlePlaces.UnknownErrorApiClientException;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import javax.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.server.ResponseStatusException;

// @RestControllerAdvice
@RequiredArgsConstructor
@ControllerAdvice
public class ExceptionHandlerAdvice {

    private static final Set<String> UNPROCESSABLE_VALIDATION_PATHS =
            Set.of("/v1/auth/login", "/v1/users", "/v1/admin/curators", "/v1/curators/places");

    private final Logger logger = LoggerFactory.getLogger(this.getClass());

    private final MessageSource messageSource;

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<?> handleValidationError(
            MethodArgumentNotValidException exception, HttpServletRequest request) {
        logger.warn("Exception Handler - Method Argument Not Valid");

        Map<String, String> errors = new HashMap<>();

        exception
                .getBindingResult()
                .getFieldErrors()
                .forEach(
                        fieldError -> {
                            String message =
                                    messageSource.getMessage(
                                            fieldError, LocaleContextHolder.getLocale());
                            errors.put(fieldError.getField(), message);
                        });

        var httpStatus =
                usesUnprocessableValidation(request)
                        ? HttpStatus.UNPROCESSABLE_ENTITY
                        : HttpStatus.BAD_REQUEST;

        var standardError =
                StandardError.builder()
                        .timestamp(Instant.now())
                        .status(httpStatus.value())
                        .error("Validation")
                        .message("Validation Error")
                        .path(request.getRequestURI())
                        .errors(errors)
                        .build();

        return ResponseEntity.status(httpStatus).body(standardError);
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<StandardError> handleInvalidCredentials(HttpServletRequest request) {
        return keyedAuthError(
                request,
                HttpStatus.UNAUTHORIZED,
                "Unauthorized",
                InvalidCredentialsException.MESSAGE_KEY);
    }

    @ExceptionHandler(UnauthenticatedException.class)
    public ResponseEntity<StandardError> handleUnauthenticated(HttpServletRequest request) {
        return keyedAuthError(
                request,
                HttpStatus.UNAUTHORIZED,
                "Unauthorized",
                UnauthenticatedException.MESSAGE_KEY);
    }

    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<StandardError> handleForbidden(HttpServletRequest request) {
        return keyedAuthError(
                request, HttpStatus.FORBIDDEN, "Forbidden", ForbiddenException.MESSAGE_KEY);
    }

    @ExceptionHandler(EmailAlreadyExistsException.class)
    public ResponseEntity<StandardError> handleEmailAlreadyExists(HttpServletRequest request) {
        return keyedAuthError(
                request, HttpStatus.CONFLICT, "Conflict", EmailAlreadyExistsException.MESSAGE_KEY);
    }

    @ExceptionHandler(WeakPasswordException.class)
    public ResponseEntity<StandardError> handleWeakPassword(
            WeakPasswordException exception, HttpServletRequest request) {
        String message =
                messageSource.getMessage(
                        exception.getMessage(), null, LocaleContextHolder.getLocale());
        Map<String, String> errors = new HashMap<>();
        errors.put("password", message);
        StandardError payload =
                StandardError.builder()
                        .timestamp(Instant.now())
                        .status(HttpStatus.UNPROCESSABLE_ENTITY.value())
                        .error("Validation")
                        .message("Validation Error")
                        .path(request.getRequestURI())
                        .errors(errors)
                        .build();
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(payload);
    }

    @ExceptionHandler(TooManyLoginAttemptsException.class)
    public ResponseEntity<StandardError> handleTooManyLoginAttempts(
            TooManyLoginAttemptsException exception, HttpServletRequest request) {
        return tooManyAttempts(
                request,
                exception.getRetryAfterSeconds(),
                TooManyLoginAttemptsException.MESSAGE_KEY);
    }

    @ExceptionHandler(TooManySignupAttemptsException.class)
    public ResponseEntity<StandardError> handleTooManySignupAttempts(
            TooManySignupAttemptsException exception, HttpServletRequest request) {
        return tooManyAttempts(
                request,
                exception.getRetryAfterSeconds(),
                TooManySignupAttemptsException.MESSAGE_KEY);
    }

    private ResponseEntity<StandardError> tooManyAttempts(
            HttpServletRequest request, long retryAfterSeconds, String messageKey) {
        ResponseEntity<StandardError> body =
                keyedAuthError(
                        request, HttpStatus.TOO_MANY_REQUESTS, "Too Many Requests", messageKey);
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(Math.max(1L, retryAfterSeconds)))
                .body(body.getBody());
    }

    private boolean usesUnprocessableValidation(HttpServletRequest request) {
        String path = request.getRequestURI();
        if (path.startsWith("/api/registration")) {
            path = path.substring("/api/registration".length());
        }
        if (UNPROCESSABLE_VALIDATION_PATHS.contains(path)) {
            return true;
        }
        return path.startsWith("/v1/curators/places/");
    }

    private ResponseEntity<StandardError> keyedAuthError(
            HttpServletRequest request, HttpStatus status, String error, String messageKey) {
        String message =
                messageSource.getMessage(
                        messageKey, null, messageKey, LocaleContextHolder.getLocale());
        StandardError payload =
                StandardError.builder()
                        .timestamp(Instant.now())
                        .status(status.value())
                        .error(error)
                        .message(message)
                        .path(request.getRequestURI())
                        .errors(new HashMap<>())
                        .build();
        return ResponseEntity.status(status).body(payload);
    }

    @ExceptionHandler(InvalidUserException.class)
    public ResponseEntity<?> handleInvalidUserExceptionError(
            InvalidUserException exception, HttpServletRequest request) {
        logger.warn("Exception Handler - Invalid User Exception");

        Map<String, String> errors = new HashMap<>();

        var httpStatus = HttpStatus.INTERNAL_SERVER_ERROR;

        var message =
                messageSource.getMessage(
                        exception.getMessage(), null, LocaleContextHolder.getLocale());

        var standardError =
                StandardError.builder()
                        .timestamp(Instant.now())
                        .status(httpStatus.value())
                        .error("Unexpected Error")
                        .message(message)
                        .path(request.getRequestURI())
                        .errors(errors)
                        .build();

        return ResponseEntity.status(httpStatus).body(standardError);
    }

    @ExceptionHandler(UserNotFoundException.class)
    public ResponseEntity<?> handleUserNotFoundExceptionError(
            UserNotFoundException exception, HttpServletRequest request) {

        logger.warn("Exception Handler - User Not Found Exception");

        Map<String, String> errors = new HashMap<>();

        var httpStatus = HttpStatus.NOT_FOUND;

        var standardError =
                StandardError.builder()
                        .timestamp(Instant.now())
                        .status(httpStatus.value())
                        .error("User Not Found")
                        .message(exception.getMessage())
                        .path(request.getRequestURI())
                        .errors(errors)
                        .build();

        return ResponseEntity.status(httpStatus).body(standardError);
    }

    @ExceptionHandler(NumberFormatException.class)
    public ResponseEntity<?> handleNumberFormatException(
            NumberFormatException exception, HttpServletRequest request) {

        String path = request.getRequestURI(); // Obtém a URL completa

        if (path.startsWith("/api/registration/")) {
            path = path.substring(17); // Remove os primeiros 17 caracteres
        }

        // Normaliza qualquer ID numérico no path para "/api/registration/v1/users/{userId}"
        if (path.matches("^/v1/users/[^/]+$")) {
            path = "/v1/users/{userId}";
        }

        switch (path) {
            case "v1/places/recommendations" -> {
                logger.warn("Exception Handler - Number Format Exception");
                return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                        .body(
                                new DefaultResponse<>(
                                        "latitude e/ou longitude no formato errado", null));
            }
            case "/v1/users/{userId}" -> {
                logger.warn("Exception Handler - Number Format Exception");

                Map<String, String> errors = Map.of("userId", "Should be a number");

                var httpStatus = HttpStatus.BAD_REQUEST;

                var message = exception.getMessage().replace("\"", "");

                var standardError =
                        StandardError.builder()
                                .timestamp(Instant.now())
                                .status(httpStatus.value())
                                .error("Invalid ID - Should be only numbers")
                                .message(message)
                                .path(request.getRequestURI())
                                .errors(errors)
                                .build();

                return ResponseEntity.status(httpStatus).body(standardError);
            }
            default -> {
                logger.warn("Exception Handler - Number Format Exception");
                return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                        .body(new DefaultResponse<>("formato errado", null));
            }
        }
    }

    @ExceptionHandler(NearbyPlacesZeroResultsApiClientException.class)
    public ResponseEntity<?> handleNearbyPlacesZeroResultsApiClientExceptionError(
            NearbyPlacesZeroResultsApiClientException exception, HttpServletRequest request) {

        logger.warn("Exception Handler - Nearby Places Zero Results Exception");

        Map<String, String> errors = new HashMap<>();

        var httpStatus = HttpStatus.NO_CONTENT;
        var message =
                messageSource.getMessage(
                        exception.getMessage(), null, LocaleContextHolder.getLocale());

        var standardError =
                StandardError.builder()
                        .timestamp(Instant.now())
                        .status(httpStatus.value())
                        .error("Zero Results")
                        .message(message)
                        .path(request.getRequestURI())
                        .errors(errors)
                        .build();

        return ResponseEntity.status(httpStatus).body(standardError);
    }

    @ExceptionHandler(NearbyPlaceInvalidRequestApiClientException.class)
    public ResponseEntity<?> handleNearbyPlaceInvalidRequestApiClientExceptionError(
            NearbyPlaceInvalidRequestApiClientException exception, HttpServletRequest request) {

        logger.warn("Exception Handler - Nearby Places Invalid Request Exception");

        Map<String, String> errors = new HashMap<>();

        var httpStatus = HttpStatus.UNPROCESSABLE_ENTITY;

        var message =
                messageSource.getMessage(
                        exception.getMessage(), null, LocaleContextHolder.getLocale());

        var standardError =
                StandardError.builder()
                        .timestamp(Instant.now())
                        .status(httpStatus.value())
                        .error("Invalid Request")
                        .message(message)
                        .path(request.getRequestURI())
                        .errors(errors)
                        .build();

        return ResponseEntity.status(httpStatus).body(standardError);
    }

    @ExceptionHandler(UnknownErrorApiClientException.class)
    public ResponseEntity<?> handleUnknownErrorApiClientExceptionError(
            UnknownErrorApiClientException exception, HttpServletRequest request) {

        logger.warn("Exception Handler - Unknown Error Api Client Exception");

        Map<String, String> errors = new HashMap<>();

        var httpStatus = HttpStatus.INTERNAL_SERVER_ERROR;

        var message =
                messageSource.getMessage(
                        exception.getMessage(), null, LocaleContextHolder.getLocale());

        var standardError =
                StandardError.builder()
                        .timestamp(Instant.now())
                        .status(httpStatus.value())
                        .error("Unknown Error Google Places")
                        .message(message)
                        .path(request.getRequestURI())
                        .errors(errors)
                        .build();

        return ResponseEntity.status(httpStatus).body(standardError);
    }

    @ExceptionHandler(PlaceDetailsZeroResultsApiClientException.class)
    public ResponseEntity<?> handlePlaceDetailsZeroResultsApiClientExceptionError(
            PlaceDetailsZeroResultsApiClientException exception, HttpServletRequest request) {

        logger.warn("Exception Handler - Place Details Zero Results Exception");

        Map<String, String> errors = new HashMap<>();

        var httpStatus = HttpStatus.NO_CONTENT;
        var message =
                messageSource.getMessage(
                        exception.getMessage(), null, LocaleContextHolder.getLocale());

        var standardError =
                StandardError.builder()
                        .timestamp(Instant.now())
                        .status(httpStatus.value())
                        .error("Zero Results")
                        .message(message)
                        .path(request.getRequestURI())
                        .errors(errors)
                        .build();

        return ResponseEntity.status(httpStatus).body(standardError);
    }

    @ExceptionHandler(PlaceDetailsNotFoundApiClientException.class)
    public ResponseEntity<?> handlePlaceNotFoundApiClientExceptionError(
            PlaceDetailsNotFoundApiClientException exception, HttpServletRequest request) {

        logger.warn("Exception Handler - Place Not Found Exception");

        Map<String, String> errors = new HashMap<>();

        var httpStatus = HttpStatus.NOT_FOUND;
        var message =
                messageSource.getMessage(
                        exception.getMessage(), null, LocaleContextHolder.getLocale());

        var standardError =
                StandardError.builder()
                        .timestamp(Instant.now())
                        .status(httpStatus.value())
                        .error("Place Not Found")
                        .message(message)
                        .path(request.getRequestURI())
                        .errors(errors)
                        .build();

        return ResponseEntity.status(httpStatus).body(standardError);
    }

    @ExceptionHandler(PlaceDetailsInvalidRequestApiClientException.class)
    public ResponseEntity<?> handlePlaceInvalidRequestApiClientExceptionError(
            PlaceDetailsInvalidRequestApiClientException exception, HttpServletRequest request) {

        logger.warn("Exception Handler - Place Invalid Request Exception");

        Map<String, String> errors = new HashMap<>();

        var httpStatus = HttpStatus.UNPROCESSABLE_ENTITY;

        var message =
                messageSource.getMessage(
                        exception.getMessage(), null, LocaleContextHolder.getLocale());

        var standardError =
                StandardError.builder()
                        .timestamp(Instant.now())
                        .status(httpStatus.value())
                        .error("Invalid Request")
                        .message(message)
                        .path(request.getRequestURI())
                        .errors(errors)
                        .build();

        return ResponseEntity.status(httpStatus).body(standardError);
    }

    @ExceptionHandler(OverQueryLimitApiClientException.class)
    public ResponseEntity<?> handleOverQueryLimitApiClientExceptionError(
            OverQueryLimitApiClientException exception, HttpServletRequest request) {

        logger.warn("Exception Handler - Place Details Over Query Limit Exception");

        Map<String, String> errors = new HashMap<>();

        var httpStatus = HttpStatus.TOO_MANY_REQUESTS;
        var message =
                messageSource.getMessage(
                        exception.getMessage(), null, LocaleContextHolder.getLocale());

        var standardError =
                StandardError.builder()
                        .timestamp(Instant.now())
                        .status(httpStatus.value())
                        .error("Over Query Limits")
                        .message(message)
                        .path(request.getRequestURI())
                        .errors(errors)
                        .build();

        return ResponseEntity.status(httpStatus).body(standardError);
    }

    @ExceptionHandler(RequestDeniedApiClientException.class)
    public ResponseEntity<?> handleORequestDeniedApiClientExceptionError(
            RequestDeniedApiClientException exception, HttpServletRequest request) {

        logger.warn("Exception Handler - Place Details Over Query Limit Exception");

        Map<String, String> errors = new HashMap<>();

        var httpStatus = HttpStatus.FORBIDDEN;
        var message =
                messageSource.getMessage(
                        exception.getMessage(), null, LocaleContextHolder.getLocale());

        var standardError =
                StandardError.builder()
                        .timestamp(Instant.now())
                        .status(httpStatus.value())
                        .error("Request Denied Google Places")
                        .message(message)
                        .path(request.getRequestURI())
                        .errors(errors)
                        .build();

        return ResponseEntity.status(httpStatus).body(standardError);
    }

    @ExceptionHandler(PlacesApiClientException.class)
    public ResponseEntity<?> handlePlacesApiClientException(
            PlacesApiClientException exception, HttpServletRequest request) {

        logger.warn("Exception Handler - Places Api Client Exception");

        Map<String, String> errors = new HashMap<>();

        var httpStatus = HttpStatus.INTERNAL_SERVER_ERROR;

        var message = exception.getMessage().replace("\"", "");

        var standardError =
                StandardError.builder()
                        .timestamp(Instant.now())
                        .status(httpStatus.value())
                        .error("Internal Server Error")
                        .message(message)
                        .path(request.getRequestURI())
                        .errors(errors)
                        .build();

        return ResponseEntity.status(httpStatus).body(standardError);
    }

    @ExceptionHandler(PlaceAlreadyExistsException.class)
    public ResponseEntity<?> handlePlaceAlreadyExistsExceptionError(
            PlaceAlreadyExistsException exception, HttpServletRequest request) {

        logger.warn("Exception Handler - Place Already Exists Exception");

        return buildI18nStandardError(
                HttpStatus.UNPROCESSABLE_ENTITY,
                "Place Already Exists",
                exception.getMessage(),
                request);
    }

    @ExceptionHandler(CityDifferentPlaceRecommendationException.class)
    public ResponseEntity<?> handlePCityDifferentPlaceRecommendationExceptionError(
            CityDifferentPlaceRecommendationException exception, HttpServletRequest request) {

        logger.warn(
                "Exception Handler - City of Recommended Place is Different between Google Place");

        return buildI18nStandardError(
                HttpStatus.BAD_REQUEST,
                "City informed is different of city registered in Google Place",
                exception.getMessage(),
                request);
    }

    @ExceptionHandler(SponsorshipNotEligibleException.class)
    public ResponseEntity<?> handleSponsorshipNotEligibleException(
            SponsorshipNotEligibleException exception, HttpServletRequest request) {

        logger.warn("Exception Handler - Sponsorship Not Eligible");

        return buildI18nStandardError(
                HttpStatus.FORBIDDEN, "Sponsorship Not Eligible", exception.getMessage(), request);
    }

    private ResponseEntity<?> buildI18nStandardError(
            HttpStatus httpStatus, String error, String messageKey, HttpServletRequest request) {

        var message = messageSource.getMessage(messageKey, null, LocaleContextHolder.getLocale());

        var standardError =
                StandardError.builder()
                        .timestamp(Instant.now())
                        .status(httpStatus.value())
                        .error(error)
                        .message(message)
                        .path(request.getRequestURI())
                        .errors(new HashMap<>())
                        .build();

        return ResponseEntity.status(httpStatus).body(standardError);
    }

    @ExceptionHandler(RecommendedPlacesNotFoundException.class)
    public final ResponseEntity<DefaultResponse<String>> handleRecommendedPlacesNotFoundException(
            RecommendedPlacesNotFoundException ex) {
        var message =
                messageSource.getMessage(
                        RecommendedPlacesNotFoundException.MESSAGE_KEY,
                        null,
                        LocaleContextHolder.getLocale());
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new DefaultResponse<>(message, null));
    }

    @ExceptionHandler(PlaceSearchRangeExceededException.class)
    public final ResponseEntity<DefaultResponse<String>> handlePlaceSearchRangeExceededException(
            PlaceSearchRangeExceededException ex) {
        var message =
                messageSource.getMessage(
                        PlaceSearchRangeExceededException.MESSAGE_KEY,
                        new Object[] {String.valueOf(ex.getLimitKm())},
                        LocaleContextHolder.getLocale());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new DefaultResponse<>(message, null));
    }

    @ExceptionHandler(PlacePageSizeExceededException.class)
    public final ResponseEntity<DefaultResponse<String>> handlePlacePageSizeExceededException(
            PlacePageSizeExceededException ex) {
        var message =
                messageSource.getMessage(
                        PlacePageSizeExceededException.MESSAGE_KEY,
                        new Object[] {ex.getMaxPageSize()},
                        LocaleContextHolder.getLocale());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new DefaultResponse<>(message, null));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public final ResponseEntity<DefaultResponse<String>> handleResponseStatusException(
            ResponseStatusException ex) {
        // log.error(ex.getMessage());
        return ResponseEntity.status(ex.getStatus())
                .body(new DefaultResponse<>(ex.getReason(), null));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public final ResponseEntity<DefaultResponse<String>>
            handleMissingServletRequestParameterException(
                    MissingServletRequestParameterException ex) {
        // log.error(ex.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new DefaultResponse<>(ex.getMessage(), null));
    }

    @ExceptionHandler(DataAccessResourceFailureException.class)
    public final ResponseEntity<DefaultResponse<String>> handleDataAccessResourceFailureException(
            DataAccessResourceFailureException ex) {
        // log.error(ex.getMessage());
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new DefaultResponse<>(ex.getMessage(), null));
    }

    @ExceptionHandler(DiscoverSnapshotUnavailableException.class)
    public ResponseEntity<StandardError> discoverSnapshotUnavailable(
            DiscoverSnapshotUnavailableException exception, HttpServletRequest request) {
        return keyedAuthError(
                request,
                HttpStatus.SERVICE_UNAVAILABLE,
                "Service Unavailable",
                DiscoverSnapshotUnavailableException.MESSAGE_KEY);
    }

    @ExceptionHandler(InvalidDiscoverRadiusException.class)
    public final ResponseEntity<DefaultResponse<String>> handleInvalidDiscoverRadiusException(
            InvalidDiscoverRadiusException ex) {
        var message =
                messageSource.getMessage(
                        InvalidDiscoverRadiusException.MESSAGE_KEY,
                        null,
                        LocaleContextHolder.getLocale());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new DefaultResponse<>(message, null));
    }

    @ExceptionHandler(InvalidDiscoverPaginationTokenException.class)
    public ResponseEntity<StandardError> invalidDiscoverToken(
            InvalidDiscoverPaginationTokenException exception, HttpServletRequest request) {
        return keyedAuthError(
                request,
                HttpStatus.UNPROCESSABLE_ENTITY,
                "Unprocessable",
                InvalidDiscoverPaginationTokenException.MESSAGE_KEY);
    }

    @ExceptionHandler(CuratorPlaceSourceInvalidException.class)
    public ResponseEntity<StandardError> invalidCuratorSource(
            CuratorPlaceSourceInvalidException exception, HttpServletRequest request) {
        return keyedAuthError(
                request, HttpStatus.UNPROCESSABLE_ENTITY, "Unprocessable", exception.getMessage());
    }

    @ExceptionHandler(PlacePersistenceConflictException.class)
    public ResponseEntity<StandardError> placePersistenceConflict(
            PlacePersistenceConflictException exception, HttpServletRequest request) {
        return keyedAuthError(
                request,
                HttpStatus.CONFLICT,
                "Conflict",
                PlacePersistenceConflictException.MESSAGE_KEY);
    }

    @ExceptionHandler(CuratorPlaceDuplicateException.class)
    public ResponseEntity<StandardError> duplicateCuratorPlace(
            CuratorPlaceDuplicateException exception, HttpServletRequest request) {
        return keyedAuthError(request, HttpStatus.CONFLICT, "Conflict", exception.getMessage());
    }

    @ExceptionHandler(TripadvisorMappingPlaceNotFoundException.class)
    public ResponseEntity<StandardError> missingTripadvisorPlace(
            TripadvisorMappingPlaceNotFoundException exception, HttpServletRequest request) {
        return keyedAuthError(request, HttpStatus.NOT_FOUND, "Not Found", exception.getMessage());
    }

    @ExceptionHandler(PlaceMissingException.class)
    public ResponseEntity<StandardError> missingPlace(
            PlaceMissingException exception, HttpServletRequest request) {
        return keyedAuthError(
                request, HttpStatus.NOT_FOUND, "Not Found", PlaceMissingException.MESSAGE_KEY);
    }

    @ExceptionHandler(DestinationMissingException.class)
    public ResponseEntity<StandardError> missingDestination(
            DestinationMissingException exception, HttpServletRequest request) {
        return keyedAuthError(
                request,
                HttpStatus.NOT_FOUND,
                "Not Found",
                DestinationMissingException.MESSAGE_KEY);
    }

    @ExceptionHandler(DedupCandidateNotFoundException.class)
    public ResponseEntity<StandardError> missingDedupCandidate(
            DedupCandidateNotFoundException exception, HttpServletRequest request) {
        return keyedAuthError(request, HttpStatus.NOT_FOUND, "Not Found", exception.getMessage());
    }

    @ExceptionHandler(DedupAlreadyResolvedException.class)
    public ResponseEntity<StandardError> resolvedDedup(
            DedupAlreadyResolvedException exception, HttpServletRequest request) {
        return keyedAuthError(request, HttpStatus.CONFLICT, "Conflict", exception.getMessage());
    }

    @ExceptionHandler(DedupDecisionInvalidException.class)
    public ResponseEntity<StandardError> invalidDedupDecision(
            DedupDecisionInvalidException exception, HttpServletRequest request) {
        return keyedAuthError(
                request, HttpStatus.UNPROCESSABLE_ENTITY, "Unprocessable", exception.getMessage());
    }

    @ExceptionHandler(JobUnknownException.class)
    public ResponseEntity<StandardError> unknownJob(
            JobUnknownException exception, HttpServletRequest request) {
        return keyedAuthError(request, HttpStatus.NOT_FOUND, "Not Found", exception.getMessage());
    }

    @ExceptionHandler(JobRunMissingException.class)
    public ResponseEntity<StandardError> missingJobRun(
            JobRunMissingException exception, HttpServletRequest request) {
        return keyedAuthError(request, HttpStatus.NOT_FOUND, "Not Found", exception.getMessage());
    }

    @ExceptionHandler(JobAlreadyRunningException.class)
    public ResponseEntity<StandardError> jobAlreadyRunning(
            JobAlreadyRunningException exception, HttpServletRequest request) {
        return keyedAuthError(request, HttpStatus.CONFLICT, "Conflict", exception.getMessage());
    }
}
