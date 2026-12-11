# MDTL AppForge – Form Builder

Only the **form builder** part of the original `index.html` platform, rebuilt as:

- `frontend/` – Angular (standalone components, signals)
- `backend/generated-server/` – Spring Boot 4 on Java 21, JPA, SQL Server by default, with an H2 local profile

## Run

Start the backend on port 8080 without Docker using the local H2 profile:

```powershell
cd backend\generated-server
.\mvnw.cmd '-P!webapp' '-Dspring-boot.run.profiles=local,secret-samples' spring-boot:run
```

Start the Angular frontend in a second terminal (port 4200, proxies `/api` to 8080):

```powershell
cd frontend
npm start
```

Open http://localhost:4200, sign up, create an application and its forms, then preview or publish them, or click **Generate application** to produce a full-stack project.

## Full-stack generator

**Generate application** turns all forms of an application into one project ZIP:

- `application.json`: the application definition (validated)
- `app.jdl`: JHipster Domain Language derived from it
- `backend/`: Spring Boot 4 / Java 21 REST API generated with the JHipster CLI (JWT, Liquibase, SQL Server in `prod`, H2 in `dev`)
- `frontend/`: Angular 22 app with login, plus a list screen and a create/edit screen per form, with the designer's validation, conditions, file uploads and links between forms
- `database/schema-mssql.sql`: SQL Server DDL

Requirements on the server running FormBuilder: the JHipster CLI 9.5 (`npm i -g generator-jhipster@9.5.0`), Node.js and Java 21. Settings are under `formbuilder.generator` in `application.yml` (workspace directory, JHipster command, timeouts, concurrency, offline Maven). Use the **Link to form** field to relate forms; it becomes a foreign key.

See `docs/PROJECT_ANALYSIS_REPORT.md` and `docs/IMPLEMENTATION_TRACKER.md`. Acceptance scripts: `scripts/acceptance-platform.mjs` and `scripts/acceptance-generated-app.mjs`.

The local H2 database is stored at `backend\generated-server\data\formbuilder`. The H2 console is at http://localhost:8080/h2-console; use JDBC URL `jdbc:h2:file:./data/formbuilder`, user `sa`, and an empty password.

## Database

| Table | Purpose |
|---|---|
| `jhi_user`, `jhi_authority` | User accounts, password hashes, and authorities |
| `application` | Applications owned by users |
| `form_definition` | Form attributes and field definitions stored as JSON |
| `form_submission` | Submissions of published forms (validated JSON) |
| `generation_job` | Generator runs: status, log, application JSON, JDL, ZIP location |

## API (JWT bearer token, except auth)

- `POST /api/auth/signup`, `POST /api/auth/login`, `GET /api/auth/me`
- `GET/POST /api/applications`, `GET/DELETE /api/applications/{id}`
- `GET/POST /api/applications/{id}/forms`
- `GET/PUT/DELETE /api/forms/{id}`
- `POST /api/forms/{id}/publish`, `POST /api/forms/{id}/unpublish`
- `GET /api/public/forms/{publicId}` (published forms only; no auth)
- `POST /api/public/forms/{publicId}/submissions` (no auth, validated), `GET /api/forms/{id}/submissions`
- `GET /api/applications/{id}/spec`, `/jdl`, `/schema-mssql.sql`; `POST /api/generator/validate`
- `POST/GET /api/applications/{id}/generations`, `GET/DELETE /api/generations/{jobId}`, `GET /api/generations/{jobId}/download`

The `local` profile is for development only. Use SQL Server and a real JWT signing secret for production; do not activate `secret-samples` in production.
