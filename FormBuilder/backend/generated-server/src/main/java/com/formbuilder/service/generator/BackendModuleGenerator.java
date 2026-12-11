package com.formbuilder.service.generator;

import com.formbuilder.service.generator.spec.AppSpec;
import com.formbuilder.service.generator.spec.AppSpec.FieldSpec;
import com.formbuilder.service.generator.spec.AppSpec.FormSpec;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * Adds the authentication, role, permission and submission module to a JHipster backend: copies the Java templates
 * from {@code /generator/backend}, writes the per-application form registry and authentication defaults, adds the
 * Liquibase changelog, and tightens the generated security configuration.
 */
final class BackendModuleGenerator {

    private BackendModuleGenerator() {}

    static final String TEMPLATE_ROOT = "/generator/backend/";

    /** Java templates relative to {@code java/}; {@code __PKG__} becomes the application's package. */
    static final List<String> JAVA_TEMPLATES = List.of(
        "domain/AdminFormPermission.java",
        "domain/AppForm.java",
        "domain/AppFormSubmission.java",
        "domain/AppSetting.java",
        "domain/AppUserProfile.java",
        "domain/AuditLog.java",
        "domain/PasswordResetToken.java",
        "domain/SubmissionHistory.java",
        "repository/AdminFormPermissionRepository.java",
        "repository/AppFormRepository.java",
        "repository/AppFormSubmissionRepository.java",
        "repository/AppSettingRepository.java",
        "repository/AppUserProfileRepository.java",
        "repository/AuditLogRepository.java",
        "repository/PasswordResetTokenRepository.java",
        "repository/SubmissionHistoryRepository.java",
        "service/formplatform/AccessService.java",
        "service/formplatform/AccountService.java",
        "service/formplatform/AdminService.java",
        "service/formplatform/AuditService.java",
        "service/formplatform/BootstrapService.java",
        "service/formplatform/DashboardService.java",
        "service/formplatform/FieldErrorsException.java",
        "service/formplatform/MailLinkService.java",
        "service/formplatform/SettingsService.java",
        "service/formplatform/SubmissionService.java",
        "service/formplatform/UserAdminService.java",
        "web/rest/PlatformAuthResource.java",
        "web/rest/PlatformDashboardResource.java",
        "web/rest/PlatformErrorHandler.java",
        "web/rest/PlatformSubmissionsResource.java",
        "web/rest/PlatformUsersResource.java"
    );

    static final String CHANGELOG = "20990101000000_form_platform.xml";

    /** JHipster tests of endpoints this module closes or restricts to the Super Admin (they assume ROLE_ADMIN / ROLE_USER access). */
    static final List<String> OBSOLETE_TEST_SUFFIXES = List.of("ResourceIT.java", "AuthenticateControllerIT.java");

    static void apply(AppSpec spec, Path backend, Consumer<String> log) throws IOException {
        String pkg = spec.application().packageName();
        Path javaRoot = backend.resolve("src/main/java").resolve(pkg.replace('.', '/'));
        if (!Files.isDirectory(javaRoot)) throw new IllegalStateException("Generated package folder not found: " + javaRoot);

        for (String t : JAVA_TEMPLATES) write(javaRoot.resolve(t), resource("java/" + t).replace("__PKG__", pkg));
        write(javaRoot.resolve("service/formplatform/FormRegistry.java"), formRegistry(spec, pkg));
        write(javaRoot.resolve("service/formplatform/AuthDefaults.java"), authDefaults(spec, pkg));
        log.accept("Added the user management module: " + (JAVA_TEMPLATES.size() + 2) + " Java files.");

        Path deletedPublic = javaRoot.resolve("web/rest/PublicUserResource.java");
        Files.deleteIfExists(deletedPublic); // its GET /api/users would clash with the user management API

        Path liquibase = backend.resolve("src/main/resources/config/liquibase");
        write(liquibase.resolve("changelog/" + CHANGELOG), resource("liquibase/form_platform.xml"));
        Path master = liquibase.resolve("master.xml");
        String m = Files.readString(master);
        String needle = "<!-- jhipster-needle-liquibase-add-incremental-changelog";
        if (!m.contains(needle)) throw new IllegalStateException("master.xml has no incremental changelog needle.");
        if (!m.contains(CHANGELOG)) {
            m = m.replace(
                needle,
                "<include file=\"config/liquibase/changelog/" + CHANGELOG + "\" relativeToChangelogFile=\"false\"/>\n    " + needle
            );
            Files.writeString(master, m);
        }
        log.accept("Liquibase: users, roles, admin permissions, submissions, history, reset tokens, audit log and settings tables.");

        patchSecurity(spec, backend.resolve("src/main/java").resolve(pkg.replace('.', '/')).resolve("config/SecurityConfiguration.java"));
        log.accept(
            "Security: /api/auth/* public; JHipster's own account endpoints closed; entity APIs, /api/admin and /management for the Super Admin only."
        );

        patchConfig(backend);
        removeObsoleteTests(backend.resolve("src/test/java").resolve(pkg.replace('.', '/')), log);
    }

    // ------------------------------------------------------------------ generated Java

    static String formRegistry(AppSpec spec, String pkg) {
        StringBuilder forms = new StringBuilder();
        for (FormSpec f : spec.forms()) {
            StringBuilder fields = new StringBuilder();
            for (FieldSpec x : f.fields()) {
                String ref = null,
                    display = null;
                if (x.isRelationship()) {
                    FormSpec target = spec
                        .forms()
                        .stream()
                        .filter(t -> t.entityName().equals(x.reference().entityName()))
                        .findFirst()
                        .orElseThrow();
                    ref = target.routePath();
                    display = x.reference().displayField();
                }
                if (!fields.isEmpty()) fields.append(",\n");
                fields
                    .append("                new Field(")
                    .append(str(x.name()))
                    .append(", ")
                    .append(str(x.label()))
                    .append(", ")
                    .append(str(x.type()))
                    .append(", ")
                    .append(str(x.javaType()))
                    .append(", ")
                    .append(str(ref))
                    .append(", ")
                    .append(str(display))
                    .append(", ")
                    .append(str(x.patternMessage()))
                    .append(')');
            }
            forms
                .append("        add(new Form(")
                .append(str(f.routePath()))
                .append(", ")
                .append(str(f.name()))
                .append(", ")
                .append(str(f.description()))
                .append(", ")
                .append(f.entityName())
                .append(".class, List.of(\n")
                .append(fields)
                .append("\n            )));\n");
        }
        StringBuilder imports = new StringBuilder();
        for (FormSpec f : spec.forms()) imports.append("import ").append(pkg).append(".domain.").append(f.entityName()).append(";\n");
        return (
            "package " +
            pkg +
            ".service.formplatform;\n\n" +
            imports +
            "import java.util.Collection;\nimport java.util.LinkedHashMap;\nimport java.util.List;\nimport java.util.Map;\nimport java.util.Set;\n" +
            "import org.springframework.http.HttpStatus;\nimport org.springframework.web.server.ResponseStatusException;\n\n" +
            "/** The forms of this application (generated by FormBuilder from application.json). The key of a form is its route path. */\n" +
            "public final class FormRegistry {\n\n" +
            "    /** @param refForm key of the linked form for reference fields, else null */\n" +
            "    public record Field(String name, String label, String type, String javaType, String refForm, String displayField, String patternMessage) {}\n\n" +
            "    public record Form(String key, String name, String description, Class<?> entity, List<Field> fields) {}\n\n" +
            "    private static final Map<String, Form> FORMS = new LinkedHashMap<>();\n\n" +
            "    private FormRegistry() {}\n\n" +
            "    private static void add(Form f) {\n        FORMS.put(f.key(), f);\n    }\n\n" +
            "    static {\n" +
            forms +
            "    }\n\n" +
            "    public static Form get(String key) {\n" +
            "        Form f = key == null ? null : FORMS.get(key);\n" +
            "        if (f == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, \"Unknown form: \" + key);\n" +
            "        return f;\n    }\n\n" +
            "    public static Collection<Form> all() {\n        return FORMS.values();\n    }\n\n" +
            "    public static Set<String> keys() {\n        return FORMS.keySet();\n    }\n}\n"
        );
    }

    static String authDefaults(AppSpec spec, String pkg) {
        StringBuilder sb = new StringBuilder();
        sb.append("        m.put(\"appName\", ").append(str(spec.application().name())).append(");\n");
        for (Map.Entry<String, String> e : spec.auth().entrySet())
            sb.append("        m.put(").append(str(e.getKey())).append(", ").append(str(e.getValue())).append(");\n");
        return (
            "package " +
            pkg +
            ".service.formplatform;\n\nimport java.util.Collections;\nimport java.util.LinkedHashMap;\nimport java.util.Map;\n\n" +
            "/** Authentication settings chosen in FormBuilder; the Super Admin can override them at run time (table app_setting). */\n" +
            "public final class AuthDefaults {\n\n    public static final Map<String, String> VALUES;\n\n    private AuthDefaults() {}\n\n" +
            "    static {\n        Map<String, String> m = new LinkedHashMap<>();\n" +
            sb +
            "        VALUES = Collections.unmodifiableMap(m);\n    }\n}\n"
        );
    }

    // ------------------------------------------------------------------ patches

    static void patchSecurity(AppSpec spec, Path file) throws IOException {
        String s = Files.readString(file);
        String anchor = ".requestMatchers(\"/api/**\").authenticated()";
        if (!s.contains(anchor)) throw new IllegalStateException("Unexpected SecurityConfiguration: '" + anchor + "' not found.");
        if (s.contains("/api/auth/login")) return;
        // JHipster's own login, registration and password reset would bypass the portal checks, lockout and settings
        s = s.replaceAll(
            "(?m)^\\s*\\.requestMatchers\\((HttpMethod\\.(GET|POST), )?\"/api/(authenticate|register|activate|account/reset-password/(init|finish))\"\\)\\.permitAll\\(\\)\\s*\\n",
            ""
        );
        s = s.replace("hasAuthority(AuthoritiesConstants.ADMIN)", "hasAuthority(\"ROLE_SUPER_ADMIN\")");
        List<String> entityPaths = new ArrayList<>();
        for (FormSpec f : spec.forms()) {
            entityPaths.add(f.apiPath());
            entityPaths.add(f.apiPath() + "/**");
        }
        String indent = s.substring(s.lastIndexOf('\n', s.indexOf(anchor)) + 1, s.indexOf(anchor));
        String block =
            ".requestMatchers(\"/api/auth/register\", \"/api/auth/login\", \"/api/auth/forgot-password\", \"/api/auth/reset-password\", \"/api/auth/verify-email\").permitAll()\n" +
            indent +
            ".requestMatchers(HttpMethod.GET, \"/api/settings/public\").permitAll()\n" +
            indent +
            ".requestMatchers(\"/api/authenticate\", \"/api/register\", \"/api/activate\", \"/api/account\", \"/api/account/**\", \"/api/authorities\", \"/api/authorities/**\").denyAll()\n" +
            indent +
            // records are created, read and changed through /api/forms and /api/submissions, which check ownership and permissions
            ".requestMatchers(" +
            String.join(", ", entityPaths.stream().map(BackendModuleGenerator::str).toList()) +
            ").hasAuthority(\"ROLE_SUPER_ADMIN\")\n" +
            indent;
        s = s.replace(anchor, block + anchor);
        Files.writeString(file, s);
    }

    static void patchConfig(Path backend) throws IOException {
        Path main = backend.resolve("src/main/resources/config/application.yml");
        String s = Files.readString(main);
        if (!s.contains("super-admin:")) {
            s +=
                "\napp:\n  auth:\n" +
                "    # address of the Angular client, used in password reset and e-mail verification links\n" +
                "    frontend-url: ${APP_FRONTEND_URL:http://localhost:4200}\n" +
                "    # write reset/verification links to the log (development only; never enable in production)\n" +
                "    log-links: ${APP_LOG_LINKS:false}\n" +
                "    # the first Super Admin is created at start-up when none exists; with no password a random one is logged once\n" +
                "    super-admin:\n" +
                "      email: ${APP_SUPER_ADMIN_EMAIL:superadmin@localhost}\n" +
                "      password: ${APP_SUPER_ADMIN_PASSWORD:}\n";
            Files.writeString(main, s);
        }
        Path dev = backend.resolve("src/main/resources/config/application-dev.yml");
        if (Files.exists(dev)) {
            String d = Files.readString(dev);
            if (!d.contains("log-links")) Files.writeString(dev, d + "\napp:\n  auth:\n    log-links: ${APP_LOG_LINKS:true}\n");
        }
    }

    static void removeObsoleteTests(Path testRoot, Consumer<String> log) throws IOException {
        Path rest = testRoot.resolve("web/rest");
        if (!Files.isDirectory(rest)) return;
        List<Path> remove;
        try (Stream<Path> files = Files.list(rest)) {
            remove = files.filter(p -> OBSOLETE_TEST_SUFFIXES.stream().anyMatch(sfx -> p.getFileName().toString().endsWith(sfx))).toList();
        }
        for (Path p : remove) Files.delete(p);
        if (!remove.isEmpty()) log.accept(
            "Removed " + remove.size() + " JHipster REST tests of endpoints that are now closed or Super-Admin only."
        );
    }

    // ------------------------------------------------------------------ helpers

    private static void write(Path file, String content) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    static String resource(String path) throws IOException {
        try (InputStream in = BackendModuleGenerator.class.getResourceAsStream(TEMPLATE_ROOT + path)) {
            if (in == null) throw new IOException("Missing generator template " + path);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** Java string literal (or null). */
    static String str(String s) {
        if (s == null) return "null";
        StringBuilder sb = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20 || c > 0x7e) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
                }
            }
        }
        return sb.append('"').toString();
    }
}
