package com.formbuilder.service.generator.spec;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Turns user-entered names into identifiers that are valid for Java, TypeScript, JDL and SQL Server. */
public final class Naming {

    private Naming() {}

    /** Java and TypeScript keywords plus names JHipster or the generated code use internally. */
    private static final Set<String> RESERVED_FIELDS = Set.of(
        "abstract",
        "assert",
        "boolean",
        "break",
        "byte",
        "case",
        "catch",
        "char",
        "class",
        "const",
        "continue",
        "default",
        "do",
        "double",
        "else",
        "enum",
        "extends",
        "final",
        "finally",
        "float",
        "for",
        "goto",
        "if",
        "implements",
        "import",
        "instanceof",
        "int",
        "interface",
        "long",
        "native",
        "new",
        "package",
        "private",
        "protected",
        "public",
        "return",
        "short",
        "static",
        "strictfp",
        "super",
        "switch",
        "synchronized",
        "this",
        "throw",
        "throws",
        "transient",
        "try",
        "void",
        "volatile",
        "while",
        "var",
        "record",
        "yield",
        "sealed",
        "true",
        "false",
        "null",
        "delete",
        "function",
        "typeof",
        "let",
        "await",
        "async",
        "export",
        "in",
        "of",
        "id",
        "constructor",
        "prototype",
        "object",
        "string",
        "number",
        "any",
        "declare",
        "module",
        "namespace",
        "type",
        "date",
        "time",
        "timestamp",
        "user",
        "order",
        "group",
        "key",
        "value",
        "values",
        "table",
        "column",
        "index",
        "select",
        "from",
        "where",
        "file",
        "level",
        "size",
        "position",
        "status",
        "action",
        "comment",
        "count",
        "current",
        "end",
        "start",
        "external",
        "global",
        "identity",
        "language",
        "limit",
        "max",
        "min",
        "option",
        "percent",
        "plan",
        "primary",
        "read",
        "references",
        "role",
        "rule",
        "schema",
        "session",
        "share",
        "sum",
        "system",
        "text",
        "top",
        "union",
        "update",
        "zone",
        "add",
        "all",
        "alter",
        "and",
        "as",
        "asc",
        "between",
        "by",
        "check",
        "create",
        "database",
        "desc",
        "distinct",
        "drop",
        "exec",
        "exists",
        "foreign",
        "full",
        "grant",
        "having",
        "insert",
        "into",
        "is",
        "join",
        "left",
        "like",
        "not",
        "or",
        "outer",
        "procedure",
        "right",
        "rowcount",
        "set",
        "trigger",
        "use",
        "view",
        "with",
        "authority",
        "authorities",
        "login",
        "entity"
    );

    /** Entity names that clash with JHipster built-in entities, generated classes or Java types. */
    private static final Set<String> RESERVED_ENTITIES = Set.of(
        "User",
        "Authority",
        "Account",
        "Audit",
        "Activate",
        "Register",
        "Health",
        "Logs",
        "Metrics",
        "Configuration",
        "Tracker",
        "Session",
        "Gateway",
        "Docs",
        "Settings",
        "Password",
        "Home",
        "Login",
        "Logout",
        "Error",
        "Admin",
        "Management",
        "Config",
        "Entity",
        "Application",
        "Object",
        "String",
        "Integer",
        "Long",
        "Boolean",
        "Class",
        "System",
        "Date",
        "Instant",
        "Record",
        "Override",
        "List",
        "Map",
        "Set",
        "Optional",
        "Constants",
        "Domain",
        "Repository",
        "Service",
        "Resource",
        "Mapper",
        "Exception",
        "Problem",
        "Main",
        "App",
        "Core",
        "Shared",
        "Layout",
        "Router",
        "Http",
        "Form",
        "Order",
        "Group",
        "Table",
        "Select",
        "Index",
        "Key",
        "Value",
        "Type",
        "Role",
        "Plan",
        "Rule",
        "Schema",
        // classes of the generated authentication and submission module
        "Submission",
        "Submissions",
        "Dashboard",
        "AuditLog",
        "Setting",
        "Permission",
        "Profile",
        "AppForm",
        "AppSetting",
        "AppUserProfile",
        "AppFormSubmission",
        "SubmissionHistory",
        "AdminFormPermission",
        "PasswordResetToken",
        "AuthDefaults",
        "FormRegistry",
        "Bootstrap",
        "Access",
        "Mail",
        "Forms",
        "Users",
        "Admins",
        "Auth"
    );

    public static List<String> words(String input) {
        List<String> out = new ArrayList<>();
        if (input == null) return out;
        // split camelCase boundaries, then everything that is not a letter or digit
        String spaced = input.replaceAll("([a-z0-9])([A-Z])", "$1 $2").replaceAll("[^A-Za-z0-9]+", " ").trim();
        if (spaced.isEmpty()) return out;
        for (String w : spaced.split("\\s+")) out.add(w);
        return out;
    }

    public static String pascal(String input) {
        StringBuilder sb = new StringBuilder();
        for (String w : words(input)) {
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1).toLowerCase(Locale.ROOT));
        }
        return sb.toString();
    }

    public static String camel(String input) {
        String p = pascal(input);
        return p.isEmpty() ? p : Character.toLowerCase(p.charAt(0)) + p.substring(1);
    }

    public static String snake(String input) {
        return String.join("_", words(input)).toLowerCase(Locale.ROOT);
    }

    public static String kebab(String input) {
        return String.join("-", words(input)).toLowerCase(Locale.ROOT);
    }

    /** A JHipster baseName: letters and digits only, starting with a letter. */
    public static String baseName(String appName) {
        String p = pascal(appName);
        if (p.isEmpty()) return "GeneratedApp";
        if (!Character.isLetter(p.charAt(0))) p = "App" + p;
        return p.length() > 50 ? p.substring(0, 50) : p;
    }

    public static String packageName(String baseName) {
        String pkg = baseName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        if (pkg.isEmpty() || !Character.isLetter(pkg.charAt(0))) pkg = "app" + pkg;
        return "com.generated." + pkg;
    }

    public static String entityName(String formName, Set<String> taken) {
        String p = pascal(formName);
        if (p.isEmpty()) p = "Form";
        if (!Character.isLetter(p.charAt(0))) p = "F" + p;
        if (p.length() > 40) p = p.substring(0, 40);
        if (RESERVED_ENTITIES.contains(p)) p = p + "Entry";
        return unique(p, taken);
    }

    public static String fieldName(String requested, String label, Set<String> taken) {
        String c = camel(requested == null || requested.isBlank() ? label : requested);
        if (c.isEmpty()) c = "field";
        if (!Character.isLetter(c.charAt(0))) c = "f" + c;
        if (c.length() > 40) c = c.substring(0, 40);
        if (isReservedField(c)) c = c + "Value";
        return unique(c, taken);
    }

    public static boolean isReservedField(String name) {
        return RESERVED_FIELDS.contains(name.toLowerCase(Locale.ROOT));
    }

    public static boolean isReservedEntity(String name) {
        return RESERVED_ENTITIES.contains(name);
    }

    public static boolean isIdentifier(String s) {
        return s != null && s.matches("[A-Za-z][A-Za-z0-9]*");
    }

    /** Naive English plural, used only as a prediction; the real REST path is read from the generated code. */
    public static String plural(String kebab) {
        if (kebab.endsWith("s") || kebab.endsWith("x") || kebab.endsWith("ch") || kebab.endsWith("sh")) return kebab + "es";
        if (kebab.matches(".*[^aeiou]y$")) return kebab.substring(0, kebab.length() - 1) + "ies";
        return kebab + "s";
    }

    private static String unique(String base, Set<String> taken) {
        String n = base;
        int i = 2;
        while (taken.contains(n.toLowerCase(Locale.ROOT))) n = base + i++;
        taken.add(n.toLowerCase(Locale.ROOT));
        return n;
    }
}
