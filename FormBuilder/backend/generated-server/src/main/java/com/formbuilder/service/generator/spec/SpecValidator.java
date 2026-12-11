package com.formbuilder.service.generator.spec;

import com.formbuilder.service.generator.spec.AppSpec.FieldSpec;
import com.formbuilder.service.generator.spec.AppSpec.FormSpec;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Validates an application JSON before anything is generated from it. Returns human-readable problems. */
public final class SpecValidator {

    private SpecValidator() {}

    static final Set<String> JAVA_TYPES = Set.of("String", "BigDecimal", "LocalDate", "Instant", "Boolean", "AnyBlob", "Relationship");
    public static final int MAX_FORMS = 50;
    public static final int MAX_FIELDS = 100;

    public static List<String> validate(AppSpec spec) {
        List<String> errors = new ArrayList<>();
        if (spec == null) return List.of("Application JSON is empty.");
        if (!AppSpec.VERSION.equals(spec.specVersion())) errors.add(
            "Unsupported specVersion '" + spec.specVersion() + "', expected " + AppSpec.VERSION + "."
        );
        if (spec.application() == null) {
            errors.add("'application' is missing.");
            return errors;
        }
        var app = spec.application();
        if (blank(app.name())) errors.add("Application name is required.");
        if (!Naming.isIdentifier(app.baseName())) errors.add(
            "Application baseName '" + app.baseName() + "' must contain only letters and digits and start with a letter."
        );
        if (app.packageName() == null || !app.packageName().matches("[a-z][a-z0-9]*(\\.[a-z][a-z0-9]*)+")) errors.add(
            "Invalid packageName '" + app.packageName() + "'."
        );
        AuthConfig.validate(spec.auth()).forEach((k, v) -> errors.add("Authentication setting '" + k + "': " + v));
        if (!"mssql".equals(app.databaseType())) errors.add("databaseType must be 'mssql'.");

        List<FormSpec> forms = spec.forms() == null ? List.of() : spec.forms();
        if (forms.isEmpty()) errors.add("The application has no forms. Create at least one form with fields before generating.");
        if (forms.size() > MAX_FORMS) errors.add("At most " + MAX_FORMS + " forms can be generated.");

        Set<String> entities = new HashSet<>();
        for (FormSpec form : forms) {
            String where = "Form '" + form.name() + "'";
            if (!Naming.isIdentifier(form.entityName())) errors.add(where + ": invalid entity name '" + form.entityName() + "'.");
            else if (Naming.isReservedEntity(form.entityName())) errors.add(
                where + ": entity name '" + form.entityName() + "' is reserved."
            );
            if (form.entityName() != null && !entities.add(form.entityName().toLowerCase(Locale.ROOT))) errors.add(
                where + ": duplicate entity name '" + form.entityName() + "'."
            );
        }
        for (FormSpec form : forms) {
            String where = "Form '" + form.name() + "'";
            List<FieldSpec> fields = form.fields() == null ? List.of() : form.fields();
            if (fields.isEmpty()) errors.add(where + " has no input fields. Add at least one field.");
            if (fields.size() > MAX_FIELDS) errors.add(where + " has more than " + MAX_FIELDS + " fields.");
            Set<String> names = new HashSet<>();
            for (FieldSpec f : fields) {
                String fw = where + ", field '" + f.label() + "'";
                if (!Naming.isIdentifier(f.name())) errors.add(fw + ": invalid field name '" + f.name() + "'.");
                else if (Naming.isReservedField(f.name())) errors.add(fw + ": field name '" + f.name() + "' is reserved.");
                if (f.name() != null && !names.add(f.name().toLowerCase(Locale.ROOT))) errors.add(
                    fw + ": duplicate field name '" + f.name() + "'."
                );
                if (!JAVA_TYPES.contains(f.javaType())) errors.add(fw + ": unsupported type '" + f.javaType() + "'.");
                if (f.minLength() != null && f.minLength() < 0) errors.add(fw + ": minimum length cannot be negative.");
                if (f.maxLength() != null && (f.maxLength() < 1 || f.maxLength() > 4000)) errors.add(
                    fw + ": maximum length must be between 1 and 4000."
                );
                if (f.minLength() != null && f.maxLength() != null && f.minLength() > f.maxLength()) errors.add(
                    fw + ": minimum length is greater than maximum length."
                );
                if (f.min() != null && f.max() != null && f.min().compareTo(f.max()) > 0) errors.add(
                    fw + ": minimum value is greater than maximum value."
                );
                if (f.pattern() != null) {
                    if (f.pattern().contains("\n") || f.pattern().contains("\r")) errors.add(fw + ": pattern must be on one line.");
                    else if (!SpecBuilder.compiles(f.pattern())) errors.add(fw + ": pattern is not a valid regular expression.");
                }
                if (("select".equals(f.type()) || "radio".equals(f.type())) && (f.options() == null || f.options().isEmpty())) errors.add(
                    fw + ": add at least one option."
                );
                if ("Relationship".equals(f.javaType())) {
                    if (f.reference() == null || f.reference().entityName() == null) errors.add(
                        fw + ": the linked form does not exist in this application."
                    );
                    else if (!entities.contains(f.reference().entityName().toLowerCase(Locale.ROOT))) errors.add(
                        fw + ": linked entity '" + f.reference().entityName() + "' is not part of the application."
                    );
                }
            }
            for (FieldSpec f : fields) {
                if (f.conditionField() != null && !names.contains(f.conditionField().toLowerCase(Locale.ROOT))) {
                    errors.add(where + ", field '" + f.label() + "': condition refers to unknown field '" + f.conditionField() + "'.");
                }
            }
        }
        return errors;
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
