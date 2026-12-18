package br.voy.application.advice;

import br.voy.application.controller.AdminCuratorController;
import br.voy.application.controller.AuthController;
import br.voy.application.controller.CuratorPlaceController;
import br.voy.application.controller.UserController;
import br.voy.domain.exception.EmailAlreadyExistsException;
import br.voy.domain.exception.ForbiddenException;
import br.voy.domain.exception.InvalidCredentialsException;
import br.voy.domain.exception.StandardError;
import br.voy.domain.exception.UnauthenticatedException;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import javax.servlet.http.HttpServletRequest;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

@Order(Ordered.HIGHEST_PRECEDENCE)
@ControllerAdvice(
        assignableTypes = {
            AuthController.class,
            AdminCuratorController.class,
            CuratorPlaceController.class,
            UserController.class
        })
public class AuthExceptionHandler {

    private final MessageSource messageSource;

    public AuthExceptionHandler(MessageSource messageSource) {
        this.messageSource = messageSource;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<StandardError> handleValidation(
            MethodArgumentNotValidException exception, HttpServletRequest request) {
        Map<String, String> errors = new HashMap<>();
        exception
                .getBindingResult()
                .getFieldErrors()
                .forEach(
                        fieldError ->
                                errors.put(
                                        fieldError.getField(),
                                        messageSource.getMessage(
                                                fieldError, LocaleContextHolder.getLocale())));
        return body(
                request, HttpStatus.UNPROCESSABLE_ENTITY, "Validation", "Validation Error", errors);
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<StandardError> handleInvalidCredentials(HttpServletRequest request) {
        return keyed(
                request,
                HttpStatus.UNAUTHORIZED,
                "Unauthorized",
                InvalidCredentialsException.MESSAGE_KEY);
    }

    @ExceptionHandler(UnauthenticatedException.class)
    public ResponseEntity<StandardError> handleUnauthenticated(HttpServletRequest request) {
        return keyed(
                request,
                HttpStatus.UNAUTHORIZED,
                "Unauthorized",
                UnauthenticatedException.MESSAGE_KEY);
    }

    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<StandardError> handleForbidden(HttpServletRequest request) {
        return keyed(request, HttpStatus.FORBIDDEN, "Forbidden", ForbiddenException.MESSAGE_KEY);
    }

    @ExceptionHandler(EmailAlreadyExistsException.class)
    public ResponseEntity<StandardError> handleEmailAlreadyExists(HttpServletRequest request) {
        return keyed(
                request, HttpStatus.CONFLICT, "Conflict", EmailAlreadyExistsException.MESSAGE_KEY);
    }

    private ResponseEntity<StandardError> keyed(
            HttpServletRequest request, HttpStatus status, String error, String messageKey) {
        String message =
                messageSource.getMessage(
                        messageKey, null, messageKey, LocaleContextHolder.getLocale());
        return body(request, status, error, message, new HashMap<>());
    }

    private ResponseEntity<StandardError> body(
            HttpServletRequest request,
            HttpStatus status,
            String error,
            String message,
            Map<String, String> errors) {
        StandardError payload =
                StandardError.builder()
                        .timestamp(Instant.now())
                        .status(status.value())
                        .error(error)
                        .message(message)
                        .path(request.getRequestURI())
                        .errors(errors)
                        .build();
        return ResponseEntity.status(status).body(payload);
    }
}
