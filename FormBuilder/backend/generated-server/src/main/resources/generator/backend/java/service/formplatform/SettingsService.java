package __PKG__.service.formplatform;

import __PKG__.domain.AppSetting;
import __PKG__.repository.AppSettingRepository;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Authentication and workflow settings: generated defaults ({@link AuthDefaults}) overridden by the Super Admin. */
@Service
@Transactional
public class SettingsService {

    /** Settings that anonymous visitors may read (needed by the login and registration pages). */
    public static final Set<String> PUBLIC_KEYS = Set.of(
        "appName",
        "registrationEnabled",
        "mobileField",
        "termsRequired",
        "termsText",
        "forgotPassword",
        "emailVerification",
        "passwordMinLength",
        "passwordRequireUpper",
        "passwordRequireLower",
        "passwordRequireDigit",
        "passwordRequireSpecial",
        "adminDashboard",
        "superAdminDashboard"
    );

    private static final Map<String, Set<String>> CHOICES = Map.of(
        "mobileField",
        Set.of("hidden", "optional", "required"),
        "userEdit",
        Set.of("never", "pending", "always")
    );

    private final AppSettingRepository repository;

    public SettingsService(AppSettingRepository repository) {
        this.repository = repository;
    }

    public String get(String key) {
        return repository
            .findById(key)
            .map(s -> s.value)
            .orElse(AuthDefaults.VALUES.get(key));
    }

    public boolean flag(String key) {
        return "true".equalsIgnoreCase(get(key));
    }

    public int number(String key) {
        try {
            return Integer.parseInt(get(key));
        } catch (RuntimeException e) {
            return Integer.parseInt(AuthDefaults.VALUES.get(key));
        }
    }

    public Map<String, String> all() {
        Map<String, String> out = new LinkedHashMap<>();
        for (String key : AuthDefaults.VALUES.keySet()) out.put(key, get(key));
        return out;
    }

    public Map<String, String> publicSettings() {
        Map<String, String> out = new LinkedHashMap<>();
        for (String key : AuthDefaults.VALUES.keySet()) if (PUBLIC_KEYS.contains(key)) out.put(key, get(key));
        return out;
    }

    public Map<String, String> update(Map<String, String> changes) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (var e : changes.entrySet()) {
            String key = e.getKey(),
                value = e.getValue() == null ? "" : e.getValue().trim();
            String def = AuthDefaults.VALUES.get(key);
            if (def == null) errors.put(key, "Unknown setting.");
            else if (CHOICES.containsKey(key) && !CHOICES.get(key).contains(value)) errors.put(key, "Allowed values: " + CHOICES.get(key));
            else if (("true".equals(def) || "false".equals(def)) && !value.equals("true") && !value.equals("false")) errors.put(
                key,
                "Use true or false."
            );
            else if (
                def.matches("\\d+") && (!value.matches("\\d{1,3}") || Integer.parseInt(value) < 6 || Integer.parseInt(value) > 128)
            ) errors.put(key, "Use a number between 6 and 128.");
            else if (value.length() > 2000) errors.put(key, "Too long.");
        }
        if (!errors.isEmpty()) throw new FieldErrorsException("Some settings are invalid.", errors);
        for (var e : changes.entrySet()) {
            AppSetting s = repository.findById(e.getKey()).orElseGet(AppSetting::new);
            s.key = e.getKey();
            s.value = e.getValue().trim();
            repository.save(s);
        }
        return all();
    }

    /** Problems with a password according to the password policy; empty when it is acceptable. */
    public List<String> passwordProblems(String password) {
        List<String> out = new ArrayList<>();
        String p = password == null ? "" : password;
        int min = number("passwordMinLength");
        if (p.length() < min) out.add("at least " + min + " characters");
        if (p.length() > 100) out.add("at most 100 characters");
        if (flag("passwordRequireUpper") && !p.matches(".*[A-Z].*")) out.add("an upper-case letter");
        if (flag("passwordRequireLower") && !p.matches(".*[a-z].*")) out.add("a lower-case letter");
        if (flag("passwordRequireDigit") && !p.matches(".*[0-9].*")) out.add("a digit");
        if (flag("passwordRequireSpecial") && !p.matches(".*[^A-Za-z0-9].*")) out.add("a special character");
        return out;
    }

    public void checkPassword(String field, String password) {
        List<String> problems = passwordProblems(password);
        if (!problems.isEmpty()) throw FieldErrorsException.single(field, "The password needs " + String.join(", ", problems) + ".");
    }

    public void requireEnabled(String key, String message) {
        if (!flag(key)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, message);
    }
}
