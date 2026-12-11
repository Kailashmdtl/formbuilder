# FormBuilder – Project Analysis Report

Analysis date: 2026-12-09. Scope: `frontend/`, `backend/generated-server/`, `backend/specification/`.

## 1. Existing architecture

| Layer | Technology | Notes |
|---|---|---|
| Frontend | Angular 22.3, standalone components, signals, TypeScript 6 | `frontend/src/app`; no UI library, own CSS design system in `styles.css` |
| Backend | Spring Boot 4.2.0, Java 21, Maven, JHipster 9.5.0 monolith (JWT) | package `com.formbuilder` |
| Database | SQL Server (dev/prod profiles), H2 file DB in `MODE=MSSQLServer` (`local` profile) | Liquibase migrations |
| Toolchain found on machine | Java 21, Node 24.21, npm 11.19, JHipster CLI 9.5.0 (global) | SQL Server and Docker are **not installed** (MySQL 5.7 and PostgreSQL 16 services exist) |

Baseline verification: the backend compiles (`mvnw -o -P!webapp compile`) and the frontend builds (`ng build`), both without errors.

### Frontend structure
- `api.service.ts` – `AuthService` (token in localStorage, signals), `authInterceptor` (bearer header, 401 → logout), `authGuard`/`guestGuard`, `Api` (REST client).
- `models.ts` – `FormField` JSON model, 16 field types, validation presets, Angular validator builder, visibility rules.
- Pages: `auth.pages.ts` (login/signup), `shell.ts` (sidebar layout), `applications.page.ts`, `app-forms.page.ts`, `builder.page.ts` (drag-and-drop designer, properties panel with Display/Data/Validation/Layout/Logic tabs, undo/redo, publish panel), `preview.page.ts`, `embed.page.ts` (public form).
- `shared/field-view.ts` – renders a field from JSON (designer and live mode).

### Backend structure
- JHipster-generated base: users, authorities, JWT (`AuthenticateController`), `ExceptionTranslator` (RFC 7807 problem details), Liquibase.
- JHipster entity CRUD resources `ApplicationResource`, `FormDefinitionResource` (admin-style, not owner-checked; not used by the Angular UI).
- Custom resources used by the UI:
  - `FormBuilderAuthResource` – `/api/auth/signup|login|me` (email login, auto-activated users).
  - `FormBuilderApiResource` – owner-checked application/form CRUD, publish/unpublish, public form endpoint.
  - `ApplicationResource` also serves `/api/applications` used by the UI (owner-scoped).

### Database (Liquibase)
| Table | Purpose | Keys / relationships |
|---|---|---|
| `jhi_user`, `jhi_authority`, `jhi_user_authority` | accounts | PKs, FK user↔authority |
| `application` | applications | FK `owner_id` → `jhi_user` |
| `form_definition` | forms; attributes and fields stored as JSON CLOBs | FK `application_id` → `application`, unique `public_id` |

## 2. Feature status (before this work)

### Implemented and working
- Sign up / login / session restore with JWT; route guards.
- Application create/list/delete, scoped to the owner.
- Form create/list/edit/delete; drag-and-drop designer with 16 field types, field properties, length/range/pattern validation presets, conditional visibility, layout widths, undo/redo.
- Preview rendered from the stored JSON with live validation.
- Publish/unpublish with public URL and iframe embed code; public, unauthenticated form endpoint.

### Partially implemented
- **Submissions**: preview and embed only validate and display values; nothing is persisted (documented in `PUBLISH_AND_EMBED.md`).
- **Specification**: `backend/specification/formbuilder.jdl` describes the *platform itself*, not user applications; it is static and hand-written.
- **Relationships between forms**: not modelled; no field can reference another form.

### Missing
- Application JSON (one document with all forms of an application).
- JSON validation and JSON → JDL conversion.
- JHipster CLI integration and isolated generation workspaces.
- Custom Angular frontend generation for user applications.
- SQL Server schema script generation.
- Generation job tracking, logs, error reporting.
- ZIP packaging and download.
- UI for any of the above.
- Automated tests for the custom FormBuilder code.

### Broken / risky
- The JHipster CRUD resources `/api/form-definitions/**` are not owner-checked (any authenticated user can read other users' forms). → Security gap.
- `.yo-rc.json` contains a JWT secret that is committed in the repository (dev-only, but must not be used in production).

## 3. Gaps

**Backend / database:** no `generation_job` table, no `form_submission` table, no generator services, no download endpoint.

**Security:** unscoped JHipster entity endpoints; generator must run an external process safely (no shell interpolation of user input, per-user workspace, path-traversal protection, owner checks on jobs and downloads, timeouts, concurrency limits).

**API integration:** no frontend calls for JSON, JDL, generation, or downloads; embed page cannot submit.

## 4. Verified feasibility of the generation approach

A trial run on this machine (`jhipster jdl app.jdl --skip-install --skip-git --force --no-insight`, `clientFramework no`) produced a Spring Boot 4.2 server in ~15 s that compiles offline with the existing Maven cache. It starts with the H2 dev database, and its REST API created, validated (HTTP 400 with field errors from JDL `pattern`/`minlength`), and related (ManyToOne) records. Two post-processing fixes were found necessary: disable the faker sample data context, and disable the Docker Compose integration in dev.

## 5. Recommended architecture

```
Builder UI ──► Application JSON (ApplicationSpecService)
                 │  validate (SpecValidator)
                 ▼
               JDL (JdlConverter) ──► JHipster CLI (JHipsterRunner, isolated workspace) ──► backend/
                 │
                 ├─► Custom Angular generator (AngularClientGenerator) ──► frontend/
                 ├─► SQL Server DDL (MssqlSchemaGenerator) ──► database/schema-mssql.sql
                 └─► README + application.json + app.jdl
                                              │
                                     ZipPackager ──► download
```

- Generation runs asynchronously as a `GenerationJob` persisted in the database (status, steps, log, error, zip path).
- Each job gets its own directory `<workspace-root>/<owner-hash>/<job-uuid>/`; the user can access only their own jobs.
- Each form becomes one entity (table + REST resource + Angular screen). A new `reference` field type links forms (ManyToOne → FK).
- Generated stack: Spring Boot (JHipster, JWT, Liquibase) with **SQL Server for prod** and H2 disk for dev; Angular 22 standalone client with a login page, a list screen, and a create/edit form screen per form.
- Since SQL Server is not installed on this machine, generated applications are verified with H2 in dev mode; the SQL Server DDL is validated by unit tests and by H2 in MSSQLServer compatibility mode.

## 6. Implementation roadmap
1. Persistence: `generation_job`, `form_submission` tables (Liquibase), entities, repositories.
2. Spec: application JSON builder plus validator, `reference` field type in the designer.
3. Converters: JSON → JDL, JSON → SQL Server DDL.
4. Generation: JHipster runner, Angular generator, post-processing, ZIP packaging, async jobs, REST API.
5. Frontend: "Generate" page (JSON/JDL view, run, progress log, download), reference fields in the builder, embed submissions, submissions list.
6. Security: lock down `/api/form-definitions/**` to admins.
7. Tests: unit tests for converters/validator, end-to-end EmployeeManagement acceptance run.

See `IMPLEMENTATION_TRACKER.md` for status per requirement.

## 7. Acceptance results (2026-12-09)

Run on this machine: Java 21, Node 24, JHipster 9.5.0, H2 (no SQL Server available).

**Platform workflow** (`scripts/acceptance-platform.mjs`, fixture `backend/generated-server/src/test/resources/generator/employee-management.json`): 21/21 checks passed: sign-up, EmployeeManagement application with Employee Registration, Leave Application and Salary Details (with links to the employee), valid application JSON, JDL, SQL Server DDL, JSON validator, 403 on unscoped admin API, embed submission validated server-side and stored, cross-user isolation (spec, generation, download), one active job per user (429), generation **with build verification** (Maven compile + npm install + ng build) succeeded in about 75 s, ZIP download.

**Generated application, run independently from the unpacked ZIP** (`scripts/acceptance-generated-app.mjs`, backend on port 8092): 18/18 checks passed: JWT required, no sample data, records persisted for all three forms, server-side validation errors per field (pattern, options, length, range, required, required relationship), conditional field, ManyToOne link read back, foreign key enforced, pagination with `X-Total-Count`, update, delete, file (BLOB) round-trip. The unpacked frontend installs and builds (`npm install && ng build`).

**Automated tests:** 59 backend tests pass (`mvnw -P!webapp test`), including 9 generator tests; one of them runs the generated SQL Server DDL in H2 MSSQLServer mode and checks the FK and CHECK constraints. The platform frontend builds.

**Not verified here:** a live SQL Server instance (prod profile and `schema-mssql.sql` against real SQL Server); interactive browser testing of the platform and generated UIs. A foreign key to a non-existent record returns HTTP 500 (JHipster default), not 400.

## 8. Generated applications: authentication, roles and submissions (acceptance, 2026-12-10)

Fixture `scripts/fixtures/employee-management-roles.json` (Employee Registration, Leave Application, Employee Feedback).

1. `node scripts/acceptance-platform.mjs scripts/fixtures/employee-management-roles.json <out.zip>`: **25/25**. This covers saving the
   auth settings (mobile required, terms required, 10-character passwords) and generating with build verification
   (backend compiles, frontend builds, 101 s).
2. The ZIP was unzipped and the backend started on port 8092 with `APP_SUPER_ADMIN_EMAIL/PASSWORD`, then
   `node scripts/acceptance-roles.mjs http://localhost:8092 <email> <password> <log>`: **76/76**:
   - the default JHipster accounts and endpoints are gone;
   - the Super Admin creates an Admin with view/approve on two of the three forms;
   - registration is checked against the policy, terms and mobile settings;
   - a user submits all three forms, and invalid data and links to other users' records are rejected;
   - a second user cannot read, edit or delete the first user's submissions (404/403);
   - the Admin cannot see the form it has no permission for, cannot delete, and cannot reach admins, settings or the JHipster admin API;
   - the Admin approves and rejects with comments, and exports CSV;
   - the user sees the approval and comment and cannot edit an approved submission;
   - User, Admin and Super Admin each change their password (the old one stops working);
   - forgot and reset work, and the token is single-use;
   - the audit log records the actions;
   - the Super Admin disables a form (users no longer see it) and deletes the Admin, whose token is then refused.
3. Platform test suite: 63 tests, 0 failures. The generated app's ArchUnit test passes with the module.
