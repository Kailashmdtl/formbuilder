package __PKG__.web.rest;

import __PKG__.service.formplatform.FieldErrorsException;
import java.util.List;
import java.util.Map;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Field validation errors in the same shape as JHipster's: {message, fieldErrors: [{objectName, field, message}]}. */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class PlatformErrorHandler {

    @ExceptionHandler(FieldErrorsException.class)
    public ResponseEntity<Map<String, Object>> fieldErrors(FieldErrorsException e) {
        List<Map<String, String>> list = e
            .getFields()
            .entrySet()
            .stream()
            .map(x -> Map.of("objectName", "request", "field", x.getKey(), "message", x.getValue()))
            .toList();
        return ResponseEntity.badRequest().body(
            Map.of("status", 400, "title", "Bad Request", "message", e.getMessage(), "detail", e.getMessage(), "fieldErrors", list)
        );
    }
}
