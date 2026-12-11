package __PKG__.service.formplatform;

import java.util.LinkedHashMap;
import java.util.Map;

/** Validation failure reported per field: rendered as HTTP 400 with {message, fieldErrors:[{field, message}]}. */
public class FieldErrorsException extends RuntimeException {

    private final Map<String, String> fields;

    public FieldErrorsException(String message, Map<String, String> fields) {
        super(message);
        this.fields = new LinkedHashMap<>(fields);
    }

    public static FieldErrorsException single(String field, String message) {
        return new FieldErrorsException(message, Map.of(field, message));
    }

    public Map<String, String> getFields() {
        return fields;
    }
}
