package com.formbuilder.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import tools.jackson.databind.JsonNode;

/**
 * Server-side validation of a submission to a published form, using the same rules as the builder:
 * required, length, range, preset/custom patterns, options and "show when" conditions.
 */
public final class SubmissionValidator {

    private SubmissionValidator() {}

    public record Result(Map<String, Object> values, Map<String, String> errors) {
        public boolean valid() {
            return errors.isEmpty();
        }
    }

    private static final Map<String, String> PRESETS = Map.of(
        "email",
        "^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$",
        "phone",
        "^\\+?[0-9\\s\\-()]{7,20}$",
        "url",
        "(?i)^https?://[^\\s/$.?#].[^\\s]*$",
        "alpha",
        "^[A-Za-z\\s]+$",
        "alphanumeric",
        "^[A-Za-z0-9\\s]+$",
        "digits",
        "^[0-9]+$"
    );
    private static final Set<String> TEXT_LIKE = Set.of("text", "textarea", "email", "password", "phone", "address", "signature");

    public static Result validate(JsonNode fields, JsonNode data) {
        Map<String, Object> values = new LinkedHashMap<>();
        Map<String, String> errors = new LinkedHashMap<>();
        if (fields == null || !fields.isArray()) return new Result(values, errors);
        JsonNode input = data != null && data.isObject() ? data : null;

        for (JsonNode f : fields) {
            String type = text(f, "type", "text");
            String name = text(f, "name", "");
            if ("html".equals(type) || name.isBlank()) continue;
            String condition = text(f, "conditionField", "");
            if (!condition.isBlank()) {
                String actual =
                    input == null || !input.has(condition) || input.get(condition).isNull() ? "" : input.get(condition).asString();
                if (!actual.equals(text(f, "conditionValue", ""))) continue; // hidden: not validated, not stored
            }
            String label = text(f, "label", name);
            JsonNode raw = input == null ? null : input.get(name);
            boolean required = f.path("required").asBoolean(false);

            if ("checkbox".equals(type)) {
                boolean checked = raw != null && (raw.isBoolean() ? raw.asBoolean() : "true".equalsIgnoreCase(raw.asString()));
                if (required && !checked) errors.put(name, label + " is required.");
                values.put(name, checked);
                continue;
            }
            String value = raw == null || raw.isNull() ? "" : raw.asString().trim();
            if (value.isEmpty()) {
                if (required) errors.put(name, label + " is required.");
                values.put(name, null);
                continue;
            }
            if (value.length() > 10_000) {
                errors.put(name, label + " is too long.");
                continue;
            }
            switch (type) {
                case "number" -> {
                    try {
                        BigDecimal n = new BigDecimal(value);
                        BigDecimal min = dec(f, "minRange"),
                            max = dec(f, "maxRange");
                        if (min != null && n.compareTo(min) < 0) errors.put(name, label + " must be at least " + min.toPlainString() + ".");
                        else if (max != null && n.compareTo(max) > 0) errors.put(
                            name,
                            label + " must be at most " + max.toPlainString() + "."
                        );
                        values.put(name, n);
                    } catch (NumberFormatException e) {
                        errors.put(name, label + " must be a number.");
                    }
                }
                case "date" -> {
                    try {
                        values.put(name, LocalDate.parse(value).toString());
                    } catch (DateTimeParseException e) {
                        errors.put(name, label + " must be a date (yyyy-mm-dd).");
                    }
                }
                case "datetime" -> {
                    try {
                        values.put(name, LocalDateTime.parse(value).toString());
                    } catch (DateTimeParseException e) {
                        errors.put(name, label + " must be a date and time.");
                    }
                }
                case "select", "radio" -> {
                    List<String> options = Arrays.stream(text(f, "options", "").split(","))
                        .map(String::trim)
                        .filter(o -> !o.isEmpty())
                        .toList();
                    if (!options.contains(value)) errors.put(name, label + ": choose one of the listed options.");
                    values.put(name, value);
                }
                default -> {
                    if (TEXT_LIKE.contains(type)) {
                        Integer minLength = integer(f, "minLength"),
                            maxLength = integer(f, "maxLength");
                        if (minLength != null && value.length() < minLength) errors.put(
                            name,
                            label + " must be at least " + minLength + " characters."
                        );
                        else if (maxLength != null && value.length() > maxLength) errors.put(
                            name,
                            label + " must be at most " + maxLength + " characters."
                        );
                        else {
                            String pattern = patternFor(f, type);
                            if (pattern != null && !matches(pattern, value)) {
                                String msg = text(f, "validationMessage", "");
                                errors.put(name, msg.isBlank() ? label + " does not have the required format." : msg);
                            }
                        }
                    }
                    values.put(name, value);
                }
            }
        }
        return new Result(values, errors);
    }

    private static String patternFor(JsonNode f, String type) {
        String validation = text(f, "validation", "none");
        String custom = text(f, "pattern", "");
        if ("custom".equals(validation)) return custom.isBlank() ? null : custom;
        if (PRESETS.containsKey(validation)) return PRESETS.get(validation);
        if ("email".equals(type) || "phone".equals(type)) return PRESETS.get(type);
        return null;
    }

    private static boolean matches(String pattern, String value) {
        try {
            return Pattern.compile(pattern).matcher(value).find();
        } catch (PatternSyntaxException e) {
            return true; // an invalid designer pattern is ignored, as in the browser
        }
    }

    private static String text(JsonNode n, String key, String fallback) {
        JsonNode v = n.get(key);
        return v == null || v.isNull() ? fallback : v.asString();
    }

    private static Integer integer(JsonNode n, String key) {
        JsonNode v = n.get(key);
        if (v == null || v.isNull() || v.asString().isBlank()) return null;
        try {
            return Integer.valueOf(v.asString().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static BigDecimal dec(JsonNode n, String key) {
        JsonNode v = n.get(key);
        if (v == null || v.isNull() || v.asString().isBlank()) return null;
        try {
            return new BigDecimal(v.asString().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
