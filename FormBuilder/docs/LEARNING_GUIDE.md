# FormBuilder: Learning Guide

A guided tour of the whole project: what each part does, which file holds which kind of code, how JHipster fits in, and how a form becomes a working full-stack application.

Read it in order the first time. Each chapter builds on the one before.

| # | Chapter |
|---|---|
| 1 | The big picture |
| 2 | Technologies you need to know |
| 3 | JHipster in 15 minutes |
| 4 | Folder map: where everything lives |
| 5 | The platform backend (Spring Boot), file by file |
| 6 | The platform frontend (Angular), file by file |
| 7 | The database and Liquibase |
| 8 | The generator: from forms to a full-stack project |
| 9 | Inside a generated application (roles, login, submissions) |
| 10 | Running, testing, debugging and changing things |

---

## 1. The big picture

This project contains **two kinds of application**, and keeping them apart is the most important idea in this guide.

```
┌──────────────────────────────── FormBuilder (the "root" / platform) ───────────────────────────────┐
│  Angular UI (frontend/, port 4200)  ──HTTP /api──►  Spring Boot API (backend/generated-server, 8080)│
│  - design forms by drag & drop                       - stores applications, forms, submissions      │
│  - publish / embed forms                             - runs the GENERATOR                           │
│  - "Generate application" button                     - database: H2 (local) / SQL Server (prod)     │
└────────────────────────────────────────────────────────────┬───────────────────────────────────────┘
                                                             │ produces a ZIP
                                                             ▼
┌──────────────────────────── A generated application (e.g. EmployeeManagement) ─────────────────────┐
│  frontend/  Angular app: login, register, dashboards, one screen per form, admin pages              │
│  backend/   Spring Boot app made by JHipster + our user/role/submission module                      │
│  database/  schema-mssql.sql for SQL Server                                                         │
│  Its OWN users: Super Admin, Admins, Users. They have nothing to do with FormBuilder accounts.        │
└────────────────────────────────────────────────────────────────────────────────────────────────────┘
```

**The life of a form, in five steps**

1. A FormBuilder user creates an **Application** (for example "EmployeeManagement").
2. Inside it they design **Forms** (Employee Registration, Leave Application, Employee Feedback). Each form is stored as JSON: its attributes and a list of fields.
3. They can **publish** a form and embed it on a website. Public submissions are then stored by FormBuilder itself.
4. They press **Generate application**. The generator turns all forms of the application into:
   - an *application JSON* (one document describing everything),
   - a *JDL* file (JHipster's modelling language),
   - a *SQL Server schema*,
   - a *Spring Boot backend* (made by running JHipster),
   - an *Angular frontend* (made by our own code generator),
   - the *authentication, roles and submissions module*.
5. The result is zipped and downloaded. It is a normal project that a developer can run, change and deploy.

---

## 2. Technologies you need to know

| Technology | Where | What it does here |
|---|---|---|
| **Java 21** | both backends | Language of the server code |
| **Spring Boot 4** | both backends | Web server, dependency injection, security, database access |
| **Spring Security + JWT** | both backends | Sign-in; every request carries `Authorization: Bearer <token>` |
| **JPA / Hibernate** | both backends | Maps Java classes (entities) to database tables |
| **Liquibase** | both backends | Creates and changes database tables with versioned XML files |
| **Maven** (`mvnw`) | both backends | Builds Java code, downloads libraries, runs tests |
| **JHipster 9.5** | platform + generator | Code generator that writes a complete Spring Boot app from a model |
| **Angular 22** | both frontends | Single-page web UI: standalone components, **signals**, reactive forms |
| **TypeScript** | both frontends | Typed JavaScript |
| **RxJS** | both frontends | `Observable`s returned by `HttpClient` |
| **Node.js / npm** | frontends, JHipster | Runs the Angular CLI and the `jhipster` command |
| **H2** | local/dev | Embedded database, no installation needed |
| **SQL Server** | production | The target database (`mssql` in JHipster terms) |
| **Jackson 3** | backends | Converts between JSON and Java (package `tools.jackson.*`) |

**Three Angular ideas used everywhere**

- **Standalone component:** a class with `@Component({ selector, imports, template })`. There are no NgModules.
- **Signal:** `count = signal(0)`. You read it with `count()`, write it with `count.set(1)`, and the template updates automatically.
- **Service with `inject()`:** `private http = inject(HttpClient);` replaces constructor injection.

**Three Spring ideas used everywhere**

- **`@RestController`** classes handle URLs (`@GetMapping("/api/x")`).
- **`@Service`** classes hold business rules and are injected through the constructor.
- **`JpaRepository<Entity, Long>`** interfaces get their database methods for free, including methods named like `findAllByOwner_Id(...)`.

---

## 3. JHipster in 15 minutes

JHipster is a **generator**. You describe your data model in **JDL** (JHipster Domain Language), run `jhipster jdl file.jdl`, and it writes a complete, production-style Spring Boot project:

- users, login with JWT, roles `ROLE_ADMIN` and `ROLE_USER`;
- one **entity class**, **repository**, **REST resource** and **Liquibase changelog** per entity;
- configuration profiles `dev` and `prod`, logging, caching, metrics (`/management/**`), and tests (including ArchUnit architecture tests).

### 3.1 The platform itself was made by JHipster

Look at `backend/generated-server/formbuilder.jdl`:

```jdl
entity Application { name String required maxlength(150)  description TextBlob ... }
entity FormDefinition { name String required ...  fieldsJson TextBlob  publicId String unique ... }
relationship ManyToOne { Application{owner(login) required} to User with builtInEntity }
relationship OneToMany { Application{forms} to FormDefinition{application required} }
application { config { baseName FormBuilder  packageName com.formbuilder  authenticationType jwt
                       prodDatabaseType mssql ... } entities * }
```

From this JHipster created `domain/Application.java`, `domain/FormDefinition.java`, their repositories, `ApplicationResource.java`, `FormDefinitionResource.java`, and the Liquibase files `20261208094822_added_entity_Application.xml` etc.

`.yo-rc.json` stores the answers JHipster used (`baseName`, `packageName`, database types, JWT secret, entity list). JHipster reads it again if you regenerate.

### 3.2 JDL cheat sheet

| JDL | Meaning |
|---|---|
| `entity Leave { reason String required minlength(10) }` | Table `leave` with a validated column |
| Types: `String Integer Long BigDecimal Boolean LocalDate Instant TextBlob AnyBlob` | Java / SQL types |
| `pattern(/^[A-Z]+$/)`, `min(1)`, `max(5)`, `unique` | Validation (both Bean Validation and DB constraints) |
| `relationship ManyToOne { Leave{employee(firstName) required} to Employee }` | Foreign key; `firstName` is the display field |
| `paginate * with pagination` | List endpoints return pages with an `X-Total-Count` header |
| `application { config { clientFramework no } }` | Backend only, no JHipster Angular UI (used by our generator) |

### 3.3 What JHipster generates per entity (example `LeaveApplication`)

| File | Kind of code |
|---|---|
| `domain/LeaveApplication.java` | JPA entity: fields, `@Column`, validation annotations, relationships |
| `repository/LeaveApplicationRepository.java` | Spring Data interface (database queries) |
| `web/rest/LeaveApplicationResource.java` | REST CRUD: `GET/POST/PUT/PATCH/DELETE /api/leave-applications` |
| `resources/config/liquibase/changelog/<timestamp>_added_entity_LeaveApplication.xml` | `CREATE TABLE` |
| `..._added_entity_constraints_LeaveApplication.xml` | Foreign keys |
| `src/test/.../LeaveApplicationResourceIT.java` | Integration test of the REST resource |

### 3.4 JHipster "needles"

Generated files contain comments such as `<!-- jhipster-needle-liquibase-add-incremental-changelog -->`. They are insertion points: JHipster (and **our generator**) put new lines just before them. Don't delete them.

### 3.5 Profiles

| Profile | File | Used for |
|---|---|---|
| (always) | `application.yml` | Common settings |
| `dev` | `application-dev.yml` | Development: H2 or local DB, Faker sample data, CORS |
| `prod` | `application-prod.yml` | Production: SQL Server, caching, no dev tools |
| `local` | `application-local.yml` | **Ours**: platform on an H2 file database, no SQL Server needed |
| `secret-samples` | `application-secret-samples.yml` | A sample JWT secret for development only |

---

## 4. Folder map: where everything lives

```
FormBuilder/
├── README.md, PUBLISH_AND_EMBED.md      how to run; how publishing/embedding works
├── docs/                                this guide, PROJECT_ANALYSIS_REPORT.md, IMPLEMENTATION_TRACKER.md
├── scripts/                             end-to-end tests in Node.js
│   ├── acceptance-platform.mjs          drives the platform API: forms → generate → download ZIP
│   ├── acceptance-generated-app.mjs     older CRUD test of a generated app
│   ├── acceptance-roles.mjs             full role workflow test of a generated app
│   └── fixtures/employee-management-roles.json   the 3 acceptance forms
├── frontend/                            PLATFORM Angular UI (the one you use at :4200)
│   └── src/app/ (api.service.ts, models.ts, app.routes.ts, pages/, shared/)
└── backend/generated-server/            PLATFORM Spring Boot backend (JHipster project)
    ├── formbuilder.jdl, .yo-rc.json     JHipster model and settings
    ├── pom.xml, mvnw(.cmd)              Maven build
    ├── src/main/java/com/formbuilder/   Java code (next chapter)
    ├── src/main/resources/
    │   ├── config/                      application*.yml, liquibase/
    │   └── generator/                   TEMPLATES copied into generated apps
    │       ├── angular/                 static Angular files of generated frontends
    │       └── backend/                 Java + Liquibase templates of the auth/submission module
    ├── src/main/webapp/                 JHipster's own Angular admin UI (not used; we build with -P!webapp)
    └── src/test/                        unit/integration tests, generator fixtures
```

**Rule of thumb:** if a file is under `resources/generator/`, it is not part of the running platform. It is **copied into generated applications**.

---

## 5. The platform backend (Spring Boot), file by file

Package root: `com.formbuilder` in `backend/generated-server/src/main/java/`.

JHipster enforces a layered architecture, checked by the ArchUnit test `TechnicalStructureTest`:

```
web.rest  (controllers: HTTP in/out)
   ↓ may use
service   (business rules)          ← web may use service; service may NOT use web
   ↓
repository (database queries)
   ↓
domain    (entities = tables)
config / security  (cross-cutting setup)
```

### 5.1 `domain/`: entities (tables)

| File | Table | Contains |
|---|---|---|
| `User.java`, `Authority.java` | `jhi_user`, `jhi_authority` | JHipster accounts and roles (`ROLE_ADMIN`, `ROLE_USER`) |
| `AbstractAuditingEntity.java` | n/a | Base class with created/modified by/date |
| `Application.java` | `application` | Name, description, owner (User), `authConfigJson` (auth settings for generated app) |
| `FormDefinition.java` | `form_definition` | Form name, `attributesJson`, `fieldsJson`, `publicId`, published flag |
| `FormSubmission.java` | `form_submission` | Submissions of **published** forms (JSON data) |
| `GenerationJob.java` | `generation_job` | One "Generate" run: status, step, log, spec, ZIP path |

### 5.2 `repository/`

One Spring Data interface per entity (`ApplicationRepository`, `FormDefinitionRepository`, `FormSubmissionRepository`, `GenerationJobRepository`, `UserRepository`, `AuthorityRepository`). Method names are the query, for example `findAllByApplication_IdOrderByCreatedAtDesc(appId)`.

### 5.3 `web/rest/`: the HTTP API

| File | Endpoints | Purpose |
|---|---|---|
| `FormBuilderAuthResource.java` | `POST /api/auth/signup`, `/login`, `GET /me` | Platform sign-up and sign-in (returns JWT) |
| `ApplicationResource.java` | `/api/applications` CRUD | Your applications (only your own; delete also removes forms, jobs, submissions) |
| `FormBuilderApiResource.java` | `/api/applications/{id}/forms`, `/api/forms/{id}`, `/publish`, `/unpublish`, `/api/public/forms/{publicId}` (+ `/submissions`), `/api/forms/{id}/submissions` | Forms, publishing, public embed, submissions |
| `GeneratorResource.java` | `/api/applications/{id}/spec`, `/jdl`, `/schema-mssql.sql`, `/auth-config`, `/generations`, `/api/generations/{job}` (+ `/download`), `/api/generator/validate` | Everything about generating |
| `FormDefinitionResource.java` | `/api/form-definitions` | JHipster's raw CRUD, restricted to ADMIN |
| `AccountResource`, `UserResource`, `AuthorityResource`, `AuthenticateController`, `PublicUserResource` | `/api/account`, `/api/admin/users`, `/api/authenticate` … | Standard JHipster account/admin endpoints |
| `errors/` | n/a | Turns exceptions into JSON "problem" responses |

### 5.4 `service/`

| File | Contains |
|---|---|
| `UserService.java`, `MailService.java` | JHipster user handling and e-mail |
| `SubmissionValidator.java` | Server-side validation of a public submission against the form's field rules |
| `generator/` | **The generator** (chapter 8) |
| `dto/`, `mapper/` | Data-transfer objects and mapping for users |

### 5.5 `config/` and `security/`

| File | Contains |
|---|---|
| `SecurityConfiguration.java` | **Which URL needs which role**: `permitAll` for login/signup/public forms, ADMIN for `/api/form-definitions/**`, `authenticated()` for the rest |
| `SecurityJwtConfiguration.java` | Creating/validating JWT tokens |
| `AsyncConfiguration.java` | Thread pool for `@Async` work (generation jobs run in the background) |
| `DatabaseConfiguration.java`, `LiquibaseConfiguration.java` | Database and migration setup |
| `CacheConfiguration.java` | Hibernate second-level cache |
| `WebConfigurer.java` | CORS and servlet setup |
| `ApplicationProperties.java` | Typed custom properties |
| `security/SecurityUtils.java` | `getCurrentUserLogin()` and similar helpers |

### 5.6 How a request flows (example: save a form)

1. Angular calls `PUT /api/forms/12` with the JSON and the `Authorization` header.
2. Spring Security checks the JWT (`SecurityJwtConfiguration`) and the URL rule (`SecurityConfiguration`).
3. `FormBuilderApiResource.update()` loads the form, **checks the application belongs to the current login**, and saves it.
4. `FormDefinitionRepository.save()` makes Hibernate run the `UPDATE`.
5. The entity is returned as JSON.

---

## 6. The platform frontend (Angular), file by file

Folder `frontend/src/app/`. Run it with `npx ng serve`. `proxy` sends `/api` to port 8080.

| File | Kind of code |
|---|---|
| `app.ts`, `app.config.ts` | Root component; providers (HTTP client + interceptor, router) |
| `app.routes.ts` | URL → page map (`/login`, `/signup`, `/apps`, `/apps/:appId`, `/apps/:appId/generate`, `/apps/:appId/forms/:formId`, `…/preview`, `…/submissions`, `/embed/:publicId`) |
| `api.service.ts` | **All HTTP calls** in one class `Api` (applications, forms, publish, submissions, spec, generator, auth-config); `errorMessage()` helper |
| `models.ts` | TypeScript interfaces: `Application`, `FormDef`, `Field`, field types (`text`, `number`, `select`, `reference`…) |
| `pages/auth.pages.ts` | Login and sign-up pages; token storage; guards |
| `pages/shell.ts` | Layout with sidebar for signed-in pages |
| `pages/applications.page.ts` | List/create/delete applications |
| `pages/app-forms.page.ts` | Forms of one application; links to builder, preview, submissions, Generate |
| `pages/builder.page.ts` | **The form designer**: palette, canvas, field properties, validation, layout, conditions, reference fields |
| `pages/preview.page.ts` | Fill in the form as a user would |
| `pages/embed.page.ts` | Public page used by the embed snippet; submits to `/api/public/...` |
| `pages/submissions.page.ts` | Submissions of a published form |
| `pages/generate.page.ts` | Application JSON / JDL / SQL tabs, Generate button, job progress/log, downloads |
| `pages/auth-settings.ts` | "Authentication and user management" card on the Generate page |
| `shared/field-view.ts` | Renders one field (used by preview and embed) |
| `shared/auto-focus.ts` | Small directive |

**Where a field type is defined:** `models.ts` (type), `builder.page.ts` (editor), `field-view.ts` (rendering), backend `SpecBuilder` (conversion to Java/JDL type). If you add a field type, touch all four.

---

## 7. The database and Liquibase

### 7.1 Platform tables

| Table | Created by |
|---|---|
| `jhi_user`, `jhi_authority`, `jhi_user_authority` | `00000000000000_initial_schema.xml` (JHipster) |
| `application` | `20261208094822_added_entity_Application.xml` |
| `form_definition` | `20261208094823_added_entity_FormDefinition.xml` |
| `generation_job`, `form_submission`, `public_id` backfill, `application.auth_config_json` | `20261209100000_added_generation_and_submission.xml` (changesets -1…-4) |

`liquibase/master.xml` lists the files in order. Seed data is in `liquibase/data/*.csv`: `user.csv` contains `admin` and `user`.

### 7.2 Rules for changing the schema

- **Never edit a changeset that already ran.** Liquibase stores a checksum in `DATABASECHANGELOG` and will refuse to start.
- Add a **new** `<changeSet id="..." author="...">`, as in the `-4` example that adds `auth_config_json`.
- Then change the entity class (`@Column`) to match.

### 7.3 Databases per environment

| Where | Database | How |
|---|---|---|
| Platform, local | H2 file `target/h2db` | profile `local` |
| Platform, production | SQL Server | profile `prod` with `spring.datasource.*` |
| Generated app, dev | H2 file | profile `dev` (default of `./mvnw`) |
| Generated app, prod | SQL Server | `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` (added by `BackendPostProcessor`) |

---

## 8. The generator: from forms to a full-stack project

Package `com.formbuilder.service.generator` (+ `spec/`). It lives under `service` because ArchUnit forbids service code from depending on web code.

### 8.1 The pipeline (`GenerationService.java`)

`GeneratorResource.start()` → `GenerationService.start()` creates a `GenerationJob` and runs it **asynchronously** in a private workspace `<root>/<sha256(login)>/<job-uuid>/`:

| Step | Class | Output |
|---|---|---|
| 0 Build the application JSON | `spec/SpecBuilder` (+ `Naming`, `AuthConfig`) | `AppSpec`: application, forms, fields, references, auth settings |
| 0 Validate | `spec/SpecValidator` | List of errors; generation stops if any |
| 1 JDL + SQL | `JdlConverter`, `MssqlSchemaGenerator` | `app.jdl`, `database/schema-mssql.sql` |
| 2 Backend | `ProcessRunner` runs `jhipster jdl app.jdl --skip-install ...` | Spring Boot project in `backend/` |
| 3 Adjust backend | `BackendPostProcessor` | dev: no Faker data, CORS for :4200; prod: DB from env vars |
| 3 Real API paths | `withActualApiPaths` | Reads JHipster's `*Resource.java` for the real REST path |
| 3 Auth & submissions module | `BackendModuleGenerator` | Copies templates, writes `FormRegistry.java` + `AuthDefaults.java`, Liquibase changelog, patches `SecurityConfiguration`, config, removes obsolete tests |
| 4 Frontend | `AngularClientGenerator` | Angular project in `frontend/` |
| 4 README | `ProjectReadme` | `README.md` for the generated project |
| 5 Verify (optional) | `mvnw compile`, `npm install`, `ng build` | Proves the project builds |
| 6 Package | `ZipPackager` | `<BaseName>.zip` (without `node_modules`, `target`, `dist`) |

The job's `log`, `currentStep` and `status` (`QUEUED/RUNNING/SUCCEEDED/FAILED`) are polled by the Generate page.

### 8.2 The application JSON (`spec/AppSpec.java`)

```json
{ "specVersion": "1.0",
  "application": { "name": "EmployeeManagement", "baseName": "EmployeeManagement",
                   "packageName": "com.generated.employeemanagement", "databaseType": "mssql" },
  "forms": [ { "name": "Leave Application", "entityName": "LeaveApplication",
               "tableName": "leave_application", "apiPath": "/api/leave-applications",
               "routePath": "leave-application",
               "fields": [ { "name": "reason", "type": "textarea", "javaType": "String",
                             "required": true, "minLength": 10 },
                           { "name": "employee", "type": "reference", "javaType": "Relationship",
                             "reference": { "entityName": "EmployeeRegistration", "displayField": "firstName" } } ] } ],
  "auth": { "registrationEnabled": "true", "passwordMinLength": "8", "approvalWorkflow": "true", ... } }
```

It is the **single input** of every later step. You can view it on the Generate page, and you can paste an edited one into "Validate JSON".

### 8.3 Naming rules (`spec/Naming.java`)

- Form "Leave Application" → entity `LeaveApplication`, table `leave_application`, route `leave-application`.
- Reserved words (Java keywords, JHipster names, and our module classes such as `Submission`, `AuditLog`, `Dashboard`) are renamed automatically.
- Duplicate names get a number suffix.

### 8.4 Templates

| Folder | Becomes in the generated app |
|---|---|
| `resources/generator/backend/java/**` | `src/main/java/<package>/...` (`__PKG__` replaced by the package name) |
| `resources/generator/backend/liquibase/form_platform.xml` | `changelog/20990101000000_form_platform.xml` |
| `resources/generator/angular/**` | Static files of the generated frontend (`{{APP_TITLE}}` replaced) |

Generated, not copied: `FormRegistry.java`, `AuthDefaults.java`, `app.routes.ts`, `forms.ts`, and per form `*.model.ts`, `*.service.ts`, `*-form.ts`.

### 8.5 Tests of the generator

`src/test/java/com/formbuilder/service/generator/GeneratorPipelineTest.java`, using the fixture `src/test/resources/generator/employee-management.json`. It covers spec building, renaming, validation, JDL, SQL (executed in H2 MSSQL mode), Angular output, escaping, backend config, registry, auth settings and security patch.

The test `appliesModuleToRealBackend` is opt-in. Run it with `-DgeneratedBackend=... -DgeneratedSpec=...` to apply the module to a real backend folder.

---

## 9. Inside a generated application

### 9.1 Folder layout

```
EmployeeManagement/
├── application.json, app.jdl, README.md
├── database/schema-mssql.sql
├── backend/  (JHipster project; package com.generated.employeemanagement)
│   └── src/main/java/.../
│       ├── domain/      EmployeeRegistration, LeaveApplication, EmployeeFeedback   ← JHipster
│       │                AppForm, AppFormSubmission, SubmissionHistory, AdminFormPermission,
│       │                AppUserProfile, PasswordResetToken, AuditLog, AppSetting    ← our module
│       ├── repository/  one per entity
│       ├── service/formplatform/   AccessService, AccountService, SubmissionService, AdminService,
│       │                UserAdminService, DashboardService, SettingsService, AuditService,
│       │                MailLinkService, BootstrapService, FormRegistry, AuthDefaults
│       └── web/rest/    Platform{Auth,Users,Submissions,Dashboard}Resource, PlatformErrorHandler
└── frontend/src/app/
    ├── core/        auth.ts (session, guards, interceptor), api.ts (REST client), ui.ts (badges, charts, dialog, pager)
    ├── pages/       login, register, password pages, profile, dashboards, submissions, detail, super-admin pages, users
    ├── entities/<form>/   <form>.model.ts, <form>.service.ts, <form>-form.ts   (one set per form)
    ├── forms.ts, app.routes.ts
```

### 9.2 Roles

| Role (authority) | Created by | Signs in at | Can |
|---|---|---|---|
| `ROLE_SUPER_ADMIN` (+ `ROLE_ADMIN`) | `BootstrapService` at first start from `APP_SUPER_ADMIN_EMAIL` / `APP_SUPER_ADMIN_PASSWORD` | `/super-admin/login` | Everything |
| `ROLE_ADMIN` | Super Admin (Administrators page) | `/admin/login` | Per form: view / edit / approve / delete / export; optionally manage users |
| `ROLE_USER` | Self-registration (`/register`) | `/login` | Own submissions only |

JHipster's default `admin/admin` and `user/user` are **deleted** by the module's Liquibase changelog, so no default password exists.

### 9.3 Who checks permissions: `AccessService`

Every service method starts with `access.current()` (the signed-in `Actor`). It then calls one of:
- `requireSuperAdmin()`,
- `requireAdminOrSuper()`,
- `require(actor, formKey, Perm.APPROVE)`.

Users only ever see rows whose `owner` is themselves. A foreign id returns **404** (not 403), so ids cannot be probed. The Angular route guards only hide screens; **the backend is the real protection**.

`BackendModuleGenerator.patchSecurity` also closes JHipster's own endpoints:
- `/api/authenticate`, `/api/register` and `/api/account/**` are denied;
- `/api/admin/**`, `/management/**` and the raw entity APIs (`/api/leave-applications`) require Super Admin.

### 9.4 How a submission works

1. The user opens `/forms/leave-application`. `LeaveApplicationFormPage` (generated) loads linkable records from `GET /api/forms/employee-registration/options`.
2. Submit → `POST /api/forms/leave-application/submissions` with the field values.
3. `SubmissionService.create`:
   - checks the form is enabled;
   - keeps only the known fields;
   - checks that each reference belongs to the user;
   - converts the JSON to the JHipster entity `LeaveApplication`;
   - runs Bean Validation;
   - saves the entity and an `AppFormSubmission` row (`form_key`, `record_id`, `owner`, `status=PENDING`);
   - writes `SubmissionHistory` and `AuditLog`.
4. An admin opens `/submissions/{id}` and presses Approve → `POST /api/submissions/{id}/review` → status `APPROVED`, comment, reviewer, history.
5. The user sees the new status on their dashboard and detail page.

**`FormRegistry`** (generated) is how the module knows each form: its key, name, entity class and fields. That is how one generic `SubmissionService` handles any number of forms.

### 9.5 Settings

Settings are chosen in FormBuilder (Generate page, card 2), saved in `application.auth_config_json`, put into `application.json` → `AuthDefaults.java`. At run time the Super Admin can override them (Settings page → table `app_setting`). `SettingsService.get(key)` = database value, else default.

### 9.6 Password reset

`MailLinkService` creates a random token and stores only its SHA-256 hash. The token expires (60 min), is single-use, and older tokens are revoked. The link is e-mailed via Spring Mail. In dev it is also logged (`app.auth.log-links=true`).

---

## 10. Running, testing, debugging and changing things

### 10.1 Run the platform

```bash
# backend (port 8080, H2 file DB, no SQL Server needed)
cd FormBuilder/backend/generated-server
./mvnw -o '-P!webapp' '-Dspring-boot.run.profiles=local,secret-samples' spring-boot:run
# frontend (port 4200)
cd FormBuilder/frontend
npx ng serve --port 4200
```

`-P!webapp` skips building JHipster's own UI in `src/main/webapp`. Our UI is `frontend/`.

### 10.2 Generate and run an application

1. In FormBuilder go to Applications → Open → **⚙ Generate application**.
2. Optionally adjust card 2 (Authentication and user management), then press **Generate project**. Tick "Verify" to check that the project compiles.
3. Wait for SUCCEEDED, then **⇩ Download ZIP**, and unzip it.
4. Start the backend: `cd backend` → set `APP_SUPER_ADMIN_EMAIL` and `APP_SUPER_ADMIN_PASSWORD` → `./mvnw` (port 8080).
5. Start the frontend: `cd frontend` → `npm install` → `npm start` (port 4200, so stop the platform UI first or use `--port 4300`).

### 10.3 Tests

| Command | What |
|---|---|
| `./mvnw -o '-P!webapp' test` (platform) | All backend tests (63), incl. generator and ArchUnit |
| `./mvnw -o '-P!webapp' test -Dtest=GeneratorPipelineTest` | Generator only |
| `npx ng build` (in a frontend) | Type-checks and builds Angular |
| `node scripts/acceptance-platform.mjs scripts/fixtures/employee-management-roles.json out.zip` | Platform end-to-end incl. real generation |
| `node scripts/acceptance-roles.mjs http://localhost:8092 <superAdminEmail> <password> <backend log>` | Role workflow on a generated app (76 checks) |

### 10.4 Debugging tips

- **A generation failed:** open the job on the Generate page and read the log. Each step prints what it did, and JHipster/Maven/npm output is included.
- **400 from the API:** the body contains `fieldErrors` (field → message) or `errors[]` for spec validation.
- **Liquibase checksum error:** you edited an old changeset. Revert it and add a new one, or delete the H2 file `target/h2db` (development only).
- **"File is locked" (H2):** another Java process still runs. Stop it, or free the port.
- **ArchUnit failure:** a class in `service` imports something from `web`. Move the code.

### 10.5 Where to make common changes

| You want to… | Change |
|---|---|
| Add a field option in the designer | `frontend/src/app/models.ts`, `pages/builder.page.ts`, `shared/field-view.ts`, `SpecBuilder.java` (+ `JdlConverter`, `AngularClientGenerator` if new type) |
| Change how generated form screens look | `AngularClientGenerator.java` (`form()`, `fieldTemplate()`) and `resources/generator/angular/src/styles.css` |
| Change dashboards/admin pages of generated apps | `resources/generator/angular/src/app/pages/*.ts` |
| Change a rule in generated apps (e.g. who may delete) | `resources/generator/backend/java/service/formplatform/*.java` |
| Add a setting for generated apps | `spec/AuthConfig.java` (default + validation), `SettingsService` template, `auth-settings.ts` (platform UI), Settings page labels |
| Add a table to generated apps | Domain + repository template, `liquibase/form_platform.xml`, add the file to `BackendModuleGenerator.JAVA_TEMPLATES` |
| Add a platform API | New method in a `web/rest/*Resource.java`, method in `frontend/src/app/api.service.ts` |
| Add a platform column | New Liquibase changeset + entity field |

After any generator change, run `GeneratorPipelineTest`, generate once with "Verify" ticked, and run the acceptance scripts.

### 10.6 Learning path (suggested order)

1. Read `formbuilder.jdl`, then `domain/Application.java` and `ApplicationResource.java`. This shows you JHipster's output.
2. Follow one request: `frontend/src/app/api.service.ts` → `FormBuilderApiResource.java` → repository.
3. Open the Generate page, view the Application JSON/JDL tabs, and compare with `SpecBuilder` and `JdlConverter`.
4. Read `GenerationService.run…` step by step with one job log next to it.
5. Unzip a generated app and find each file listed in chapter 9.1.
6. Read `AccessService` and `SubmissionService` in a generated app: this is where the security lives.
7. Make a small change (e.g. a label on the user dashboard template), generate, and see it in the new app.

---

*Related documents:*
- `README.md`: quick start.
- `PUBLISH_AND_EMBED.md`: publishing and embedding.
- `docs/PROJECT_ANALYSIS_REPORT.md`: analysis and acceptance results.
- `docs/IMPLEMENTATION_TRACKER.md`: what is done and what is open.
