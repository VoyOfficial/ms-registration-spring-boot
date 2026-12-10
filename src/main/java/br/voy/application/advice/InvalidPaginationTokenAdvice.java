package br.voy.application.advice;

import br.voy.application.controller.response.DefaultResponse;
import br.voy.domain.exception.InvalidPaginationTokenException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class InvalidPaginationTokenAdvice {

    private final Logger logger = LoggerFactory.getLogger(this.getClass());

    private final MessageSource messageSource;

    public InvalidPaginationTokenAdvice(MessageSource messageSource) {
        this.messageSource = messageSource;
    }

    @ExceptionHandler(InvalidPaginationTokenException.class)
    public ResponseEntity<DefaultResponse<String>> handle(InvalidPaginationTokenException ex) {
        logger.warn("Invalid pagination token: {}", ex.getReason());
        String message =
                messageSource.getMessage(
                        InvalidPaginationTokenException.MESSAGE_KEY,
                        null,
                        LocaleContextHolder.getLocale());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new DefaultResponse<>(message, null));
    }
}
