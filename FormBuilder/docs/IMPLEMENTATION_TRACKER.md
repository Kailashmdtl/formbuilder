# Implementation Tracker

Statuses: **COMPLETED** (implemented and verified) · **PARTIALLY COMPLETED** · **MISSING** · **NEEDS TESTING** (implemented, not verified).
Last updated: 2026-12-09.

## Platform (FormBuilder itself)

| # | Requirement | Status | Evidence / notes |
|---|---|---|---|
| 1 | Registration / login (JWT) | COMPLETED | Existing; exercised by `scripts/acceptance-platform.mjs` (signup, token use) |
| 2 | Application management (owner-scoped) | COMPLETED | Existing; e2e verifies another user gets 404 |
| 3 | Drag-and-drop form designer, 16 field types, validation, conditions | COMPLETED | Existing; frontend builds |
| 4 | **Link-to-form (`reference`) field type** | COMPLETED | New palette item + "Linked form" selector in the Data tab; becomes ManyToOne/FK |
| 5 | Preview from stored JSON | COMPLETED | Existing |
| 6 | Publish / unpublish / embed | COMPLETED | Existing |
| 7 | **Bug: second unpublished form could not be created** (UNIQUE `public_id` + SQL Server NULL semantics) | COMPLETED | Every form now gets a `publicId` at creation; Liquibase changeset `20261209100000-3` backfills NULLs. Found during e2e |
| 8 | **Persist embed submissions with server-side validation** | COMPLETED | `form_submission` table, `POST /api/public/forms/{publicId}/submissions`, `SubmissionValidator`; e2e: invalid → 400 with field errors, valid → 201 |
| 9 | **Submissions page + CSV export** | COMPLETED | `/apps/:appId/forms/:formId/submissions`; CSV escapes formula prefixes |
| 10 | **Security: `/api/form-definitions/**` was readable by any user** | COMPLETED | Restricted to `ROLE_ADMIN`; e2e verifies 403 |

## Generator pipeline

| # | Requirement | Status | Evidence / notes |
|---|---|---|---|
| 11 | Application JSON (all forms of an app) | COMPLETED | `SpecBuilder`, `GET /api/applications/{id}/spec`; unit test round-trips JSON |
| 12 | JSON validation | COMPLETED | `SpecValidator` (names, reserved words, lengths, ranges, regex compile, options, references, conditions); `POST /api/generator/validate`; unit tests |
| 13 | JSON → JDL converter | COMPLETED | `JdlConverter`; unit test; JHipster consumes it in e2e |
| 14 | JHipster CLI integration | COMPLETED | `ProcessRunner` (no shell, timeout, tree kill) runs `jhipster jdl` per job; e2e |
| 15 | Spring Boot backend generation | COMPLETED | JHipster 9.5 server, post-processed (`BackendPostProcessor`): no faker data, CORS 4200, prod DB from env vars |
| 16 | Custom Angular frontend generation | COMPLETED | `AngularClientGenerator`: login, home, per-form list + create/edit screens with generated validators, conditions, file upload, linked-record drop-downs |
| 17 | SQL Server schema + migrations | COMPLETED | Liquibase changelogs (JHipster, `mssql` prod) + `database/schema-mssql.sql` (`MssqlSchemaGenerator`); DDL executed in H2 MSSQL mode in unit test incl. FK and CHECK violations |
| 18 | Generated REST APIs + persistence | COMPLETED | See acceptance test below |
| 19 | Async jobs, log, status, history | COMPLETED | `generation_job` table, `GenerationService`, Generate page polls status/log |
| 20 | ZIP packaging + download | COMPLETED | `ZipPackager` (excludes node_modules/target/dist), owner-checked download; e2e |
| 21 | Isolated per-user workspaces | COMPLETED | `<root>/<sha256(login)>/<job-uuid>/`, stub `.yo-rc.json` stops Yeoman walking up, path checks, per-user active-job limit (429), pool size limit, cleanup on delete |
| 22 | Optional build verification | COMPLETED | `verifyBuild`: mvnw compile + npm install + ng build inside the job |
| 23 | Interrupted jobs after restart | COMPLETED | Marked FAILED on startup |
| 24 | Architecture rules (ArchUnit) | COMPLETED | Generator lives in `service.generator`; full backend test suite passes |

## Generated applications: authentication, roles and submissions

Added to every generated app by `BackendModuleGenerator` (templates in `src/main/resources/generator/backend/`) and the Angular templates in `generator/angular/`.

| # | Requirement | Status | Implementation / verification |
|---|---|---|---|
| A1 | Registration, login (user/admin/super-admin portals), logout, me, profile | COMPLETED | `PlatformAuthResource` + `AccountService`; portal checked on the server; 5 failures lock for 15 min |
| A2 | Change password (all roles), forgot/reset, e-mail verification | COMPLETED | SHA-256-hashed single-use tokens, 60 min (reset); no account enumeration; links logged in dev only |
| A3 | No hardcoded super-admin password; JHipster `admin/admin`, `user/user` removed | COMPLETED | Liquibase deletes them; `BootstrapService` creates the Super Admin from `APP_SUPER_ADMIN_EMAIL/PASSWORD` or logs a random one once |
| A4 | RBAC: Super Admin, Admin with per-form permissions (view/edit/approve/delete/export, manage users), User sees own data only | COMPLETED | `AccessService` used by every service; foreign ids answer 404; tested with a second user and a restricted admin |
| A5 | Backend enforcement, ID tampering, admin ≠ super admin | COMPLETED | Security config patched: JHipster's own login/register/account/authority APIs closed, entity APIs + `/api/admin/**` + `/management/**` Super Admin only |
| A6 | Submissions: create, view, edit, approve/reject/reopen, export CSV, delete, history | COMPLETED | `SubmissionService`; status workflow; edits by users return to Pending; CSV formula injection neutralised; delete refused when referenced |
| A7 | Users / admins management APIs | COMPLETED | `/api/users`, `/api/admins` (+ default permissions, reset link) |
| A8 | Dashboards user / admin / super admin with real data | COMPLETED | `DashboardService` (aggregate queries), `/api/dashboard/*` |
| A9 | Database: users, roles, permissions, admin profiles, forms, submissions, history, reset tokens, audit log, settings; FKs, indexes | COMPLETED | Changelog `20990101000000_form_platform.xml` (JHipster `jhi_user`/`jhi_authority`/`jhi_user_authority` are User/Role/UserRole) |
| A10 | Audit logging | COMPLETED | `AuditService` (own transaction); `/api/audit-logs` |
| A11 | Angular: role-aware shell and guards, auth pages, dashboards with charts, submissions table (filter/search/paging/export), detail with review + history, admins CRUD with permission matrix, users, forms on/off, audit, settings, dialogs | COMPLETED | Static templates + generated form pages calling `/api/forms/{key}/submissions`; `ng build` passes in the generation job |
| A12 | FormBuilder section "Authentication and user management" | COMPLETED | `AuthConfig` defaults/validation, `application.auth_config_json`, `GET/PUT /api/applications/{id}/auth-config`, card on the Generate page; values go into `application.json` → `AuthDefaults.java`; Super Admin can change them at run time |
| A13 | Acceptance: EmployeeManagement (Registration, Leave, Feedback), full role workflow | COMPLETED | `scripts/acceptance-platform.mjs` (25/25) + `scripts/acceptance-roles.mjs` (76/76) against the generated app |
| A14 | Browser (click-through) testing of the generated UI | NEEDS TESTING | Built and type-checked; exercised through the API, not with a browser |
| A15 | E-mail delivery | PARTIALLY COMPLETED | Uses Spring Mail when configured; failures are logged, not fatal; not tested against a real SMTP server |
| A16 | Rate limiting beyond account lockout | MISSING | No IP-based throttling of `/api/auth/*` |

## Acceptance test – EmployeeManagement

See section "Acceptance results" in `PROJECT_ANALYSIS_REPORT.md`.

## Known limitations

| Item | Status | Notes |
|---|---|---|
| Testing against a real SQL Server instance | NEEDS TESTING | No SQL Server/Docker on the build machine. Generated apps were run on H2; the SQL Server DDL was validated in H2 MSSQL mode. Run once against SQL Server before production. |
| Required checkbox on the server | PARTIALLY COMPLETED | Client enforces "must be checked"; the server enforces "not null" only (JDL has no `assertTrue`). |
| Conditional ("show when") required fields | PARTIALLY COMPLETED | Enforced in the client; nullable in the database because they may be hidden. |
| Custom regex dialect | PARTIALLY COMPLETED | Patterns must be valid in both Java and JavaScript; the validator checks Java syntax only. |
| Password-type fields | PARTIALLY COMPLETED | Stored as plain text in generated apps (they are ordinary form data, not credentials). Account passwords are BCrypt-hashed. |
| Workspace retention policy | MISSING | Workspaces are deleted with the job/application, but there is no automatic expiry. |
