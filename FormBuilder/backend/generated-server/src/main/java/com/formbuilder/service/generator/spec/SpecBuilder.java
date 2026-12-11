package com.formbuilder.service.generator.spec;

import com.formbuilder.service.generator.spec.AppSpec.ApplicationInfo;
import com.formbuilder.service.generator.spec.AppSpec.FieldSpec;
import com.formbuilder.service.generator.spec.AppSpec.FormSpec;
import com.formbuilder.service.generator.spec.AppSpec.ReferenceSpec;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import tools.jackson.databind.JsonNode;

/**
 * Builds the application JSON from the forms designed in the builder. Pure function of its input, so it is
 * unit-testable without a database.
 */
public final class SpecBuilder {

    private SpecBuilder() {}

    /** Input: one designed form as stored by the builder. */
    public record SourceForm(Long id, String name, JsonNode attributes, JsonNode fields) {}

    static final Map<String, String[]> PRESETS = Map.of(
        "email",
        new String[] { "^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$", "Enter a valid email address." },
        "phone",
        new String[] { "^\\+?[0-9\\s\\-()]{7,20}$", "Enter a valid phone number." },
        "url",
        new String[] { "^https?://[^\\s/$.?#].[^\\s]*$", "Enter a valid URL starting with http:// or https://." },
        "alpha",
        new String[] { "^[A-Za-z\\s]+$", "Use letters only." },
        "alphanumeric",
        new String[] { "^[A-Za-z0-9\\s]+$", "Use letters and numbers only." },
        "digits",
        new String[] { "^[0-9]+$", "Use digits only." }
    );

    private static final Set<String> SHORT_TEXT = Set.of("text", "email", "password", "phone", "select", "radio", "hidden", "signature");
    private static final Set<String> LONG_TEXT = Set.of("textarea", "address");

    public static AppSpec build(Long appId, String appName, String appDescription, List<SourceForm> sources) {
        String baseName = Naming.baseName(appName);
        ApplicationInfo info = new ApplicationInfo(appId, appName, baseName, Naming.packageName(baseName), appDescription, "mssql");

        // pass 1: entity names, so references can be resolved
        Set<String> takenEntities = new HashSet<>();
        Map<Long, String> entityByFormId = new LinkedHashMap<>();
        for (SourceForm s : sources) entityByFormId.put(s.id(), Naming.entityName(s.name(), takenEntities));

        // pass 2: fields
        List<FormSpec> forms = new ArrayList<>();
        Map<Long, List<FieldSpec>> fieldsByForm = new HashMap<>();
        for (SourceForm s : sources) {
            List<FieldSpec> fields = buildFields(s.fields(), entityByFormId);
            fieldsByForm.put(s.id(), fields);
        }
        // pass 3: display fields of references (first text-like field of the target form, else "id")
        for (SourceForm s : sources) {
            List<FieldSpec> resolved = new ArrayList<>();
            for (FieldSpec f : fieldsByForm.get(s.id())) {
                if (f.reference() != null) {
                    String display = fieldsByForm
                        .getOrDefault(f.reference().formId(), List.of())
                        .stream()
                        .filter(t -> "String".equals(t.javaType()))
                        .map(FieldSpec::name)
                        .findFirst()
                        .orElse("id");
                    f = withReference(f, new ReferenceSpec(f.reference().formId(), f.reference().entityName(), display));
                }
                resolved.add(f);
            }
            String entity = entityByFormId.get(s.id());
            String kebab = Naming.kebab(entity);
            JsonNode attrs = s.attributes();
            forms.add(
                new FormSpec(
                    s.id(),
                    s.name(),
                    entity,
                    Naming.snake(entity),
                    "/api/" + Naming.plural(kebab),
                    kebab,
                    text(attrs, "description"),
                    orDefault(text(attrs, "submitLabel"), "Submit"),
                    resolved
                )
            );
        }
        return new AppSpec(AppSpec.VERSION, info, forms);
    }

    private static List<FieldSpec> buildFields(JsonNode fieldsJson, Map<Long, String> entityByFormId) {
        List<FieldSpec> out = new ArrayList<>();
        if (fieldsJson == null || !fieldsJson.isArray()) return out;
        Set<String> taken = new HashSet<>();
        Map<String, String> renamed = new HashMap<>();
        List<JsonNode> raw = new ArrayList<>();
        for (JsonNode f : fieldsJson) {
            String type = orDefault(text(f, "type"), "text");
            if ("html".equals(type)) continue; // static content, not persisted
            if ("reference".equals(type) && !entityByFormId.containsKey(longOrNull(f, "refFormId"))) continue; // dangling link
            String original = text(f, "name");
            String name = Naming.fieldName(original, text(f, "label"), taken);
            if (original != null) renamed.put(original, name);
            raw.add(f);
        }
        Set<String> taken2 = new HashSet<>();
        for (JsonNode f : raw) {
            String type = orDefault(text(f, "type"), "text");
            String name = Naming.fieldName(text(f, "name"), text(f, "label"), taken2);
            String label = orDefault(text(f, "label"), name);
            boolean required = bool(f, "required");
            Integer minLength = null,
                maxLength = null;
            BigDecimal min = null,
                max = null;
            String javaType;
            String pattern = null,
                patternMessage = null;
            List<String> options = List.of();
            ReferenceSpec ref = null;

            if (SHORT_TEXT.contains(type) || LONG_TEXT.contains(type)) {
                javaType = "String";
                minLength = intOrNull(f, "minLength");
                maxLength = intOrNull(f, "maxLength");
                if (maxLength == null) maxLength = LONG_TEXT.contains(type) ? 4000 : 255;
                String validation = orDefault(text(f, "validation"), "none");
                String custom = text(f, "pattern");
                if ("custom".equals(validation) && custom != null && !custom.isBlank()) {
                    pattern = custom;
                } else if (PRESETS.containsKey(validation)) {
                    pattern = PRESETS.get(validation)[0];
                    patternMessage = PRESETS.get(validation)[1];
                } else if (PRESETS.containsKey(type)) {
                    // email / phone fields get their format by default
                    pattern = PRESETS.get(type)[0];
                    patternMessage = PRESETS.get(type)[1];
                }
                if ("select".equals(type) || "radio".equals(type)) {
                    options = Arrays.stream(orDefault(text(f, "options"), "").split(","))
                        .map(String::trim)
                        .filter(o -> !o.isEmpty())
                        .distinct()
                        .toList();
                    if (!options.isEmpty()) {
                        pattern = "^(" + String.join("|", options.stream().map(SpecBuilder::quoteRegex).toList()) + ")$";
                        patternMessage = "Choose one of the listed options.";
                    }
                }
                String msg = text(f, "validationMessage");
                if (pattern != null && msg != null && !msg.isBlank()) patternMessage = msg;
                if (pattern != null && patternMessage == null) patternMessage = "Value does not match the required format.";
            } else if ("number".equals(type)) {
                javaType = "BigDecimal";
                min = decOrNull(f, "minRange");
                max = decOrNull(f, "maxRange");
            } else if ("date".equals(type)) {
                javaType = "LocalDate";
            } else if ("datetime".equals(type)) {
                javaType = "Instant";
            } else if ("checkbox".equals(type)) {
                javaType = "Boolean";
            } else if ("file".equals(type)) {
                javaType = "AnyBlob";
            } else if ("reference".equals(type)) {
                javaType = "Relationship";
                Long target = longOrNull(f, "refFormId");
                ref = new ReferenceSpec(target, entityByFormId.get(target), null);
            } else {
                javaType = "String";
                maxLength = 255;
            }
            String cond = text(f, "conditionField");
            out.add(
                new FieldSpec(
                    name,
                    label,
                    type,
                    javaType,
                    required,
                    bool(f, "readonly"),
                    minLength,
                    maxLength,
                    min,
                    max,
                    pattern,
                    patternMessage,
                    options,
                    orDefault(text(f, "placeholder"), ""),
                    orDefault(text(f, "helpText"), ""),
                    orDefault(text(f, "defaultValue"), ""),
                    orDefault(text(f, "layout"), "full"),
                    cond == null || cond.isBlank() ? null : renamed.getOrDefault(cond, cond),
                    cond == null || cond.isBlank() ? null : orDefault(text(f, "conditionValue"), ""),
                    ref
                )
            );
        }
        return out;
    }

    private static FieldSpec withReference(FieldSpec f, ReferenceSpec r) {
        return new FieldSpec(
            f.name(),
            f.label(),
            f.type(),
            f.javaType(),
            f.required(),
            f.readonly(),
            f.minLength(),
            f.maxLength(),
            f.min(),
            f.max(),
            f.pattern(),
            f.patternMessage(),
            f.options(),
            f.placeholder(),
            f.helpText(),
            f.defaultValue(),
            f.layout(),
            f.conditionField(),
            f.conditionValue(),
            r
        );
    }

    static String quoteRegex(String s) {
        return s.replaceAll("([\\\\^$.|?*+()\\[\\]{}/-])", "\\\\$1");
    }

    private static String text(JsonNode n, String key) {
        if (n == null) return null;
        JsonNode v = n.get(key);
        return v == null || v.isNull() ? null : v.asString();
    }

    private static boolean bool(JsonNode n, String key) {
        JsonNode v = n.get(key);
        return v != null && (v.isBoolean() ? v.asBoolean() : "true".equalsIgnoreCase(v.asString()));
    }

    private static Integer intOrNull(JsonNode n, String key) {
        JsonNode v = n.get(key);
        if (v == null || v.isNull() || v.asString().isBlank()) return null;
        try {
            return v.isNumber() ? v.asInt() : Integer.valueOf(v.asString().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Long longOrNull(JsonNode n, String key) {
        JsonNode v = n.get(key);
        if (v == null || v.isNull() || v.asString().isBlank()) return null;
        try {
            return v.isNumber() ? v.asLong() : Long.valueOf(v.asString().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static BigDecimal decOrNull(JsonNode n, String key) {
        JsonNode v = n.get(key);
        if (v == null || v.isNull() || v.asString().isBlank()) return null;
        try {
            return new BigDecimal(v.asString().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String orDefault(String s, String d) {
        return s == null || s.isBlank() ? d : s;
    }

    static boolean compiles(String regex) {
        try {
            Pattern.compile(regex);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
