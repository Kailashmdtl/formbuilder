package com.formbuilder.service.generator.spec;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * The "application JSON": one document describing an application and all of its forms.
 * It is the single input of every generator (JDL, Angular, SQL Server schema).
 */
public record AppSpec(String specVersion, ApplicationInfo application, List<FormSpec> forms, Map<String, String> auth) {
    /** Authentication settings with every key present (missing ones take their defaults). */
    public AppSpec {
        auth = AuthConfig.merge(auth);
    }

    public AppSpec(String specVersion, ApplicationInfo application, List<FormSpec> forms) {
        this(specVersion, application, forms, null);
    }

    public static final String VERSION = "1.0";

    public record ApplicationInfo(Long id, String name, String baseName, String packageName, String description, String databaseType) {}

    public record FormSpec(
        Long formId,
        String name,
        String entityName,
        String tableName,
        String apiPath,
        String routePath,
        String description,
        String submitLabel,
        List<FieldSpec> fields
    ) {
        public FormSpec withApiPath(String path) {
            return new FormSpec(formId, name, entityName, tableName, path, routePath, description, submitLabel, fields);
        }
    }

    /**
     * @param type      the builder field type (text, number, select, reference, ...)
     * @param javaType  the JDL/Java type the field is persisted as (String, BigDecimal, LocalDate, Instant, Boolean, AnyBlob, Relationship)
     * @param pattern   regular expression enforced on both client and server (null when none)
     */
    public record FieldSpec(
        String name,
        String label,
        String type,
        String javaType,
        boolean required,
        boolean readonly,
        Integer minLength,
        Integer maxLength,
        BigDecimal min,
        BigDecimal max,
        String pattern,
        String patternMessage,
        List<String> options,
        String placeholder,
        String helpText,
        String defaultValue,
        String layout,
        String conditionField,
        String conditionValue,
        ReferenceSpec reference
    ) {
        @JsonIgnore
        public boolean isRelationship() {
            return reference != null;
        }

        /** Conditional fields can be hidden and left empty, so the database only enforces unconditional ones. */
        @JsonIgnore
        public boolean serverRequired() {
            return required && conditionField == null;
        }

        @JsonIgnore
        public String columnName() {
            return Naming.snake(name) + (isRelationship() ? "_id" : "");
        }
    }

    /** A many-to-one link from this field's form to another form of the same application. */
    public record ReferenceSpec(Long formId, String entityName, String displayField) {}
}
