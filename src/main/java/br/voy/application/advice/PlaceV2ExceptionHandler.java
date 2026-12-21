package br.voy.application.advice;

import br.voy.domain.exception.CuratorPlaceDuplicateException;
import br.voy.domain.exception.DedupAlreadyResolvedException;
import br.voy.domain.exception.DedupCandidateNotFoundException;
import br.voy.domain.exception.DedupDecisionInvalidException;
import br.voy.domain.exception.InvalidDiscoverPaginationTokenException;
import br.voy.domain.exception.TripadvisorMappingPlaceNotFoundException;
import javax.servlet.http.HttpServletRequest;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class PlaceV2ExceptionHandler {

    private final MessageSource messageSource;

    public PlaceV2ExceptionHandler(MessageSource messageSource) {
        this.messageSource = messageSource;
    }

    @ExceptionHandler(InvalidDiscoverPaginationTokenException.class)
    public ResponseEntity<StandardErrorBody> invalidDiscoverToken(
            InvalidDiscoverPaginationTokenException exception, HttpServletRequest request) {
        return error(
                HttpStatus.UNPROCESSABLE_ENTITY,
                "Unprocessable",
                InvalidDiscoverPaginationTokenException.MESSAGE_KEY,
                request);
    }

    @ExceptionHandler(CuratorPlaceDuplicateException.class)
    public ResponseEntity<StandardErrorBody> duplicate(
            CuratorPlaceDuplicateException exception, HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, "Conflict", exception.getMessage(), request);
    }

    @ExceptionHandler(TripadvisorMappingPlaceNotFoundException.class)
    public ResponseEntity<StandardErrorBody> missingTripadvisorPlace(
            TripadvisorMappingPlaceNotFoundException exception, HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, "Not Found", exception.getMessage(), request);
    }

    @ExceptionHandler(DedupCandidateNotFoundException.class)
    public ResponseEntity<StandardErrorBody> missing(
            DedupCandidateNotFoundException exception, HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, "Not Found", exception.getMessage(), request);
    }

    @ExceptionHandler(DedupAlreadyResolvedException.class)
    public ResponseEntity<StandardErrorBody> resolved(
            DedupAlreadyResolvedException exception, HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, "Conflict", exception.getMessage(), request);
    }

    @ExceptionHandler(DedupDecisionInvalidException.class)
    public ResponseEntity<StandardErrorBody> invalid(
            DedupDecisionInvalidException exception, HttpServletRequest request) {
        return error(
                HttpStatus.UNPROCESSABLE_ENTITY, "Unprocessable", exception.getMessage(), request);
    }

    private ResponseEntity<StandardErrorBody> error(
            HttpStatus status, String error, String messageKey, HttpServletRequest request) {
        String message =
                messageSource.getMessage(messageKey, null, LocaleContextHolder.getLocale());
        return ResponseEntity.status(status)
                .body(
                        new StandardErrorBody(
                                status.value(), error, message, request.getRequestURI()));
    }

    public static final class StandardErrorBody {
        private final int status;
        private final String error;
        private final String message;
        private final String path;

        public StandardErrorBody(int status, String error, String message, String path) {
            this.status = status;
            this.error = error;
            this.message = message;
            this.path = path;
        }

        public int getStatus() {
            return status;
        }

        public String getError() {
            return error;
        }

        public String getMessage() {
            return message;
        }

        public String getPath() {
            return path;
        }
    }
}
