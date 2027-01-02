package br.voy.application.advice;

import br.voy.application.controller.response.DefaultResponse;
import br.voy.domain.exception.InvalidRecommendationCoordinateException;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class InvalidRecommendationCoordinateAdvice {

    private final MessageSource messageSource;

    public InvalidRecommendationCoordinateAdvice(MessageSource messageSource) {
        this.messageSource = messageSource;
    }

    @ExceptionHandler(InvalidRecommendationCoordinateException.class)
    public ResponseEntity<DefaultResponse<String>> handle(
            InvalidRecommendationCoordinateException ex) {
        String message =
                messageSource.getMessage(ex.getMessage(), null, LocaleContextHolder.getLocale());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new DefaultResponse<>(message, null));
    }
}
