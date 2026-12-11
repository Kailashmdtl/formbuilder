package com.formbuilder.service.generator;

import static org.assertj.core.api.Assertions.assertThat;

import com.formbuilder.service.SubmissionValidator;
import com.formbuilder.service.generator.spec.AppSpec;
import com.formbuilder.service.generator.spec.AppSpec.FieldSpec;
import com.formbuilder.service.generator.spec.AppSpec.FormSpec;
import com.formbuilder.service.generator.spec.SpecBuilder;
import com.formbuilder.service.generator.spec.SpecBuilder.SourceForm;
import com.formbuilder.service.generator.spec.SpecValidator;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

class GeneratorPipelineTest {

    private final ObjectMapper mapper = JsonMapper.builder().build();

    private AppSpec employeeManagement() throws Exception {
        String json;
        try (InputStream in = getClass().getResourceAsStream("/generator/employee-management.json")) {
            json = new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\"@0\"", "101");
        }
        JsonNode forms = mapper.readTree(json);
        List<SourceForm> sources = new ArrayList<>();
        long id = 101;
        for (JsonNode f : forms) sources.add(new SourceForm(id++, f.get("name").asString(), f.get("attributes"), f.get("fields")));
        return SpecBuilder.build(7L, "Employee Management", "HR system", sources);
    }

    @Test
    void buildsApplicationJsonWithAllForms() throws Exception {
        AppSpec spec = employeeManagement();
        assertThat(spec.application().baseName()).isEqualTo("EmployeeManagement");
        assertThat(spec.application().packageName()).isEqualTo("com.generated.employeemanagement");
        assertThat(spec.forms())
            .extracting(FormSpec::entityName)
            .containsExactly("EmployeeRegistration", "LeaveApplication", "SalaryDetails");

        FormSpec reg = spec.forms().getFirst();
        assertThat(reg.fields()).extracting(FieldSpec::name).doesNotContain("intro"); // html content is not persisted
        FieldSpec email = field(reg, "email");
        assertThat(email.pattern()).isNotNull();
        FieldSpec dept = field(reg, "department");
        assertThat(dept.options()).containsExactly("HR", "IT", "Finance", "Operations");
        assertThat(dept.pattern()).isEqualTo("^(HR|IT|Finance|Operations)$");
        assertThat(field(reg, "contractEndDate").serverRequired()).isFalse();
        assertThat(field(reg, "photo").javaType()).isEqualTo("AnyBlob");

        FieldSpec employee = field(spec.forms().get(1), "employee");
        assertThat(employee.reference().entityName()).isEqualTo("EmployeeRegistration");
        assertThat(employee.reference().displayField()).isEqualTo("firstName");
        assertThat(SpecValidator.validate(spec)).isEmpty();

        // the JSON round-trips
        AppSpec back = mapper.readValue(mapper.writeValueAsString(spec), AppSpec.class);
        assertThat(back).isEqualTo(spec);
        assertThat(mapper.writeValueAsString(spec)).doesNotContain("serverRequired").doesNotContain("columnName");
    }

    @Test
    void renamesReservedAndDuplicateNames() {
        JsonNode fields = mapper.readTree(
            """
            [{"type":"text","label":"Date","name":"date"},{"type":"text","label":"Id","name":"id"},
             {"type":"text","label":"A","name":"name"},{"type":"text","label":"B","name":"name"},
             {"type":"text","label":"","name":"1st place"}]"""
        );
        AppSpec spec = SpecBuilder.build(
            1L,
            "my app!",
            null,
            List.of(new SourceForm(1L, "User", null, fields), new SourceForm(2L, "user", null, fields))
        );
        assertThat(spec.application().baseName()).isEqualTo("MyApp");
        assertThat(spec.forms()).extracting(FormSpec::entityName).containsExactly("UserEntry", "UserEntry2");
        assertThat(spec.forms().getFirst().fields())
            .extracting(FieldSpec::name)
            .containsExactly("dateValue", "idValue", "name", "name2", "f1stPlace");
        assertThat(SpecValidator.validate(spec)).isEmpty();
    }

    @Test
    void reportsInvalidSpecs() {
        JsonNode fields = mapper.readTree(
            """
            [{"type":"text","label":"A","name":"a","minLength":10,"maxLength":5},
             {"type":"number","label":"N","name":"n","minRange":9,"maxRange":1},
             {"type":"text","label":"P","name":"p","validation":"custom","pattern":"([a-z"},
             {"type":"select","label":"S","name":"s","options":""}]"""
        );
        AppSpec spec = SpecBuilder.build(
            1L,
            "App",
            null,
            List.of(new SourceForm(1L, "Form One", null, fields), new SourceForm(2L, "Empty", null, null))
        );
        List<String> errors = SpecValidator.validate(spec);
        assertThat(errors)
            .anyMatch(e -> e.contains("minimum length is greater"))
            .anyMatch(e -> e.contains("minimum value is greater"))
            .anyMatch(e -> e.contains("not a valid regular expression"))
            .anyMatch(e -> e.contains("add at least one option"))
            .anyMatch(e -> e.contains("Form 'Empty' has no input fields"));
        assertThat(SpecValidator.validate(SpecBuilder.build(1L, "App", null, List.of()))).anyMatch(e -> e.contains("no forms"));
    }

    @Test
    void convertsToJdl() throws Exception {
        String jdl = JdlConverter.toJdl(employeeManagement());
        assertThat(jdl)
            .contains("baseName EmployeeManagement")
            .contains("prodDatabaseType mssql")
            .contains("entity EmployeeRegistration {")
            .contains("  firstName String required minlength(2) maxlength(50) pattern(/^[A-Za-z\\s]+$/)")
            .contains("  department String required maxlength(255) pattern(/^(HR|IT|Finance|Operations)$/)")
            .contains("  contractEndDate LocalDate\n")
            .contains("  photo AnyBlob\n")
            .contains("  numberOfDays BigDecimal required min(0.5) max(60)")
            .contains("  agreeToPolicy Boolean required")
            .contains("  LeaveApplication{employee(firstName) required} to EmployeeRegistration")
            .contains("  SalaryDetails{employee(firstName) required} to EmployeeRegistration")
            .contains("paginate * with pagination");
        assertThat(JdlConverter.escapeSlashes("^https?://x$")).isEqualTo("^https?:\\/\\/x$");
        assertThat(JdlConverter.escapeSlashes("a\\/b")).isEqualTo("a\\/b");
    }

    @Test
    void sqlServerSchemaRunsInH2CompatibilityMode() throws Exception {
        String sql = MssqlSchemaGenerator.toSql(employeeManagement());
        assertThat(sql)
            .contains("CREATE TABLE [employee_registration]")
            .contains("[photo] VARBINARY(MAX) NULL")
            .contains("FOREIGN KEY ([employee_id]) REFERENCES [employee_registration] ([id])");
        try (
            Connection c = DriverManager.getConnection("jdbc:h2:mem:ddl;MODE=MSSQLServer;DATABASE_TO_LOWER=TRUE", "sa", "");
            Statement st = c.createStatement()
        ) {
            for (String part : sql.split("\nGO\n")) {
                String stmt = part.replaceAll("(?m)^--.*$", "").trim();
                if (stmt.isEmpty() || stmt.startsWith("IF NOT EXISTS")) continue;
                st.execute(stmt);
            }
            st.execute(
                "INSERT INTO employee_registration (id, first_name, last_name, email, date_of_birth, department, join_date, employment_type, agree_to_policy) VALUES (1,'Jane','Doe','j@x.io','1990-01-01','IT','2026-01-01','Full-time',1)"
            );
            st.execute(
                "INSERT INTO salary_details (id, employee_id, base_salary, currency, effective_from, bank_account) VALUES (1, 1, 5000, 'USD', '2026-01-01', 'ACC12345')"
            );
            assertThatSqlFails(
                st,
                "INSERT INTO salary_details (id, employee_id, base_salary, currency, effective_from, bank_account) VALUES (2, 99, 5000, 'USD', '2026-01-01', 'ACC12345')"
            );
            assertThatSqlFails(
                st,
                "INSERT INTO salary_details (id, employee_id, base_salary, currency, effective_from, bank_account) VALUES (3, 1, -1, 'USD', '2026-01-01', 'ACC12345')"
            );
        }
    }

    private static void assertThatSqlFails(Statement st, String sql) {
        try {
            st.execute(sql);
            throw new AssertionError("Expected failure: " + sql);
        } catch (SQLException expected) {
            // constraint violated
        }
    }

    @Test
    void rendersAngularScreensForEveryForm(@TempDir Path dir) throws Exception {
        AppSpec spec = employeeManagement();
        List<String> files = AngularClientGenerator.generate(spec, dir);
        assertThat(files).contains(
            "package.json",
            "src/app/app.routes.ts",
            "src/app/forms.ts",
            "src/app/entities/employee-registration/employee-registration-form.ts",
            "src/app/entities/salary-details/salary-details.service.ts",
            "src/app/pages/register.page.ts",
            "src/app/pages/admin-dashboard.page.ts",
            "src/app/pages/super-admin.pages.ts"
        );
        String routes = Files.readString(dir.resolve("src/app/app.routes.ts"));
        assertThat(routes)
            .contains("{ path: 'super-admin/login', component: LoginPage, canActivate: [guestGuard], data: { portal: 'super-admin' } }")
            .contains("{ path: 'super-admin/admins', component: AdminsPage, canActivate: [roleGuard], data: { roles: SUPER } }")
            .contains("{ path: 'forms/leave-application', component: LeaveApplicationFormPage }");
        assertThat(Files.readString(dir.resolve("src/app/entities/leave-application/leave-application.service.ts")))
            .contains("`/api/forms/${this.formKey}/submissions`")
            .contains("readonly formKey = \"leave-application\";");
        String form = Files.readString(dir.resolve("src/app/entities/leave-application/leave-application-form.ts"));
        assertThat(form)
            .contains("import { EmployeeRegistrationService } from '../employee-registration/employee-registration.service';")
            .contains("employee: new FormControl<number | null>(null, [Validators.required])")
            .contains("numberOfDays: new FormControl<number | null>(null, [Validators.required, Validators.min(0.5), Validators.max(60)])")
            .contains("readonly submitLabel = \"Apply for leave\";");
        String reg = Files.readString(dir.resolve("src/app/entities/employee-registration/employee-registration-form.ts"));
        assertThat(reg)
            .contains("{ field: \"contractEndDate\", when: \"employmentType\", equals: \"Contract\" }")
            .contains("agreeToPolicy: new FormControl<boolean | null>(false, [Validators.requiredTrue])")
            .contains("(change)=\"onFile('photo', $event)\"");
        assertThat(Files.readString(dir.resolve("src/index.html"))).contains("<title>Employee Management</title>");
    }

    @Test
    void escapesUserTextInGeneratedCode() {
        assertThat(AngularClientGenerator.html("{{x}} @if `${a}` <b>"))
            .doesNotContain("{")
            .doesNotContain("@")
            .doesNotContain("`")
            .doesNotContain("$")
            .doesNotContain("<");
        assertThat(AngularClientGenerator.ts("a\"b\\c\n")).isEqualTo("\"a\\\"b\\\\c\\n\"");
    }

    @Test
    void validatesPublicSubmissions() throws Exception {
        JsonNode fields;
        try (InputStream in = getClass().getResourceAsStream("/generator/employee-management.json")) {
            fields = mapper.readTree(in).get(0).get("fields");
        }
        JsonNode ok = mapper.readTree(
            """
            {"firstName":"Jane","lastName":"Doe","email":"jane@example.com","dateOfBirth":"1990-02-03","department":"IT",
             "joinDate":"2026-01-01","employmentType":"Full-time","contractEndDate":"","agreeToPolicy":true,"unknown":"dropped"}"""
        );
        SubmissionValidator.Result r = SubmissionValidator.validate(fields, ok);
        assertThat(r.errors()).isEmpty();
        assertThat(r.values()).containsEntry("firstName", "Jane").doesNotContainKey("unknown").doesNotContainKey("contractEndDate");

        JsonNode bad = mapper.readTree(
            """
            {"firstName":"J1","email":"nope","dateOfBirth":"x","department":"Sales","employmentType":"Contract","agreeToPolicy":false}"""
        );
        Map<String, String> errors = SubmissionValidator.validate(fields, bad).errors();
        assertThat(errors).containsKeys(
            "firstName",
            "lastName",
            "email",
            "dateOfBirth",
            "department",
            "joinDate",
            "contractEndDate",
            "agreeToPolicy"
        );
    }

    @Test
    void postProcessesGeneratedBackendConfig(@TempDir Path dir) throws Exception {
        Path cfg = dir.resolve("src/main/resources/config");
        Files.createDirectories(cfg);
        Files.writeString(
            cfg.resolve("application-dev.yml"),
            "  liquibase:\n    contexts: dev, faker\n  cors:\n    allowed-origins: 'http://localhost:8100'\n"
        );
        Files.writeString(
            cfg.resolve("application-prod.yml"),
            "  datasource:\n    url: jdbc:sqlserver://localhost:1433;database=X;encrypt=false\n    hikari:\n"
        );
        BackendPostProcessor.apply(dir, line -> {});
        assertThat(Files.readString(cfg.resolve("application-dev.yml")))
            .contains("contexts: dev\n")
            .contains("'http://localhost:4200,http://localhost:8100'");
        assertThat(Files.readString(cfg.resolve("application-prod.yml"))).contains(
            "    url: ${DB_URL:jdbc:sqlserver://localhost:1433;database=X;encrypt=false}\n    username: ${DB_USERNAME:sa}\n    password: ${DB_PASSWORD:}"
        );
    }

    @Test
    void generatesFormRegistryAndAuthDefaults() throws Exception {
        AppSpec spec = employeeManagement();
        String registry = BackendModuleGenerator.formRegistry(spec, "com.example.app");
        assertThat(registry)
            .contains("package com.example.app.service.formplatform;")
            .contains("import com.example.app.domain.LeaveApplication;");
        for (FormSpec f : spec.forms()) assertThat(registry).contains("add(new Form(\"" + f.routePath() + "\"", f.entityName() + ".class");
        // a reference field names the key of the linked form
        assertThat(registry).contains(", \"Relationship\", \"employee-registration\", ");
        String defaults = BackendModuleGenerator.authDefaults(spec, "com.example.app");
        assertThat(defaults).contains("m.put(\"registrationEnabled\", \"true\");").contains("m.put(\"appName\", \"Employee Management\");");
        assertThat(BackendModuleGenerator.str("a\"b\\c\u00e9")).isEqualTo("\"a\\\"b\\\\c\\u00e9\"");
    }

    @Test
    void validatesAuthenticationSettings() throws Exception {
        AppSpec base = employeeManagement();
        AppSpec bad = new AppSpec(
            base.specVersion(),
            base.application(),
            base.forms(),
            Map.of("passwordMinLength", "3", "userEdit", "sometimes", "registrationEnabled", "maybe")
        );
        assertThat(String.join("\n", SpecValidator.validate(bad)))
            .contains("passwordMinLength")
            .contains("userEdit")
            .contains("registrationEnabled");
        assertThat(SpecValidator.validate(base)).isEmpty();
        assertThat(base.auth()).containsEntry("approvalWorkflow", "true").containsKey("adminDefaultApprove");
    }

    @Test
    void securesGeneratedBackend(@TempDir Path dir) throws Exception {
        AppSpec spec = employeeManagement();
        Path cfg = dir.resolve("SecurityConfiguration.java");
        Files.writeString(
            cfg,
            """
                    .requestMatchers(HttpMethod.POST, "/api/authenticate").permitAll()
                    .requestMatchers(HttpMethod.GET, "/api/authenticate").permitAll()
                    .requestMatchers("/api/register").permitAll()
                    .requestMatchers("/api/activate").permitAll()
                    .requestMatchers("/api/account/reset-password/init").permitAll()
                    .requestMatchers("/api/account/reset-password/finish").permitAll()
                    .requestMatchers("/api/admin/**").hasAuthority(AuthoritiesConstants.ADMIN)
                    .requestMatchers("/api/**").authenticated()
                    .requestMatchers("/management/**").hasAuthority(AuthoritiesConstants.ADMIN)
            """
        );
        BackendModuleGenerator.patchSecurity(spec, cfg);
        String s = Files.readString(cfg);
        assertThat(s)
            .doesNotContain("\"/api/register\").permitAll()")
            .doesNotContain("AuthoritiesConstants.ADMIN")
            .contains("\"/api/auth/login\"")
            .contains(".denyAll()")
            .contains("\"" + spec.forms().getFirst().apiPath() + "/**\"");
        assertThat(s.indexOf("denyAll")).isLessThan(s.indexOf("\"/api/**\").authenticated()"));
    }

    /** Opt-in: -DgeneratedBackend=<JHipster backend folder> -DgeneratedSpec=<application.json> applies the module there. */
    @Test
    void appliesModuleToRealBackend() throws Exception {
        String backend = System.getProperty("generatedBackend"),
            specFile = System.getProperty("generatedSpec");
        org.junit.jupiter.api.Assumptions.assumeTrue(backend != null && specFile != null);
        AppSpec spec = mapper.readValue(Files.readString(Path.of(specFile)), AppSpec.class);
        BackendModuleGenerator.apply(spec, Path.of(backend), System.out::println);
        String frontend = System.getProperty("generatedFrontend");
        if (frontend != null) AngularClientGenerator.generate(spec, Path.of(frontend));
    }

    private static FieldSpec field(FormSpec form, String name) {
        return form
            .fields()
            .stream()
            .filter(f -> f.name().equals(name))
            .findFirst()
            .orElseThrow();
    }
}
