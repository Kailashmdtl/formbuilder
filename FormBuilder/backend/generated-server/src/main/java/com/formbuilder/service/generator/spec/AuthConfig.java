package com.formbuilder.service.generator.spec;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * "Authentication and user management" settings of a generated application. They become the generated
 * application's defaults; its Super Admin can change them later at run time.
 */
public final class AuthConfig {

    private AuthConfig() {}

    /** Every setting with its default value; the order is the order shown in the UI. */
    public static final Map<String, String> DEFAULTS;
    /** Settings restricted to a fixed list of values. */
    public static final Map<String, List<String>> CHOICES = Map.of(
        "mobileField",
        List.of("hidden", "optional", "required"),
        "userEdit",
        List.of("never", "pending", "always"),
        "defaultUserRole",
        List.of("ROLE_USER")
    );

    static {
        Map<String, String> d = new LinkedHashMap<>();
        d.put("registrationEnabled", "true");
        d.put("mobileField", "optional");
        d.put("termsRequired", "false");
        d.put("termsText", "I agree to the terms of use and the privacy policy.");
        d.put("emailVerification", "false");
        d.put("forgotPassword", "true");
        d.put("passwordMinLength", "8");
        d.put("passwordRequireUpper", "true");
        d.put("passwordRequireLower", "true");
        d.put("passwordRequireDigit", "true");
        d.put("passwordRequireSpecial", "false");
        d.put("defaultUserRole", "ROLE_USER");
        d.put("adminDashboard", "true");
        d.put("superAdminDashboard", "true");
        d.put("approvalWorkflow", "true");
        d.put("userEdit", "pending");
        d.put("adminDefaultView", "true");
        d.put("adminDefaultEdit", "false");
        d.put("adminDefaultApprove", "true");
        d.put("adminDefaultDelete", "false");
        d.put("adminDefaultExport", "true");
        DEFAULTS = java.util.Collections.unmodifiableMap(d);
    }

    /** Defaults overlaid with the given values; unknown keys are dropped. */
    public static Map<String, String> merge(Map<String, String> values) {
        Map<String, String> out = new LinkedHashMap<>(DEFAULTS);
        if (values != null) values.forEach((k, v) -> {
            if (DEFAULTS.containsKey(k) && v != null) out.put(k, v.trim());
        });
        return out;
    }

    /** Problems with the given values, keyed by setting; empty when valid. */
    public static Map<String, String> validate(Map<String, String> values) {
        Map<String, String> errors = new LinkedHashMap<>();
        if (values == null) return errors;
        values.forEach((key, raw) -> {
            String def = DEFAULTS.get(key);
            String value = raw == null ? "" : raw.trim();
            if (def == null) errors.put(key, "Unknown setting.");
            else if (CHOICES.containsKey(key) && !CHOICES.get(key).contains(value)) errors.put(
                key,
                "Allowed values: " + String.join(", ", CHOICES.get(key)) + "."
            );
            else if (("true".equals(def) || "false".equals(def)) && !"true".equals(value) && !"false".equals(value)) errors.put(
                key,
                "Use true or false."
            );
            else if (
                def.matches("\\d+") && (!value.matches("\\d{1,3}") || Integer.parseInt(value) < 6 || Integer.parseInt(value) > 128)
            ) errors.put(key, "Use a number between 6 and 128.");
            else if (value.length() > 2000) errors.put(key, "At most 2000 characters.");
        });
        return errors;
    }
}
