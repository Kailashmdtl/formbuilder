# Publish and embed a form

## Local development

1. Start Spring Boot with the local H2 profile from `backend\generated-server`:

   ```powershell
   .\mvnw.cmd '-P!webapp' '-Dspring-boot.run.profiles=local,secret-samples' spring-boot:run
   ```

2. Start the Angular frontend from `frontend`:

   ```powershell
   npm start
   ```

   It serves on `http://localhost:4200` and proxies `/api` requests to the backend on port 8080.

3. Sign in, open a form in the builder, and click **Publish / Export**.
4. Copy the public URL or iframe code shown in the publishing panel.
5. Paste the iframe code into the page of the other application.

Example:

```html
<iframe
  src="http://localhost:4200/embed/REPLACE_WITH_PUBLIC_ID"
  width="100%"
  height="700"
  style="border:0;"
  title="Published form">
</iframe>
```

The public URL is served by the Angular application. It retrieves the published form definition from `GET /api/public/forms/{publicId}`. That endpoint is intentionally unauthenticated and returns only forms whose published flag is true. Publishing and unpublishing remain authenticated and owner-checked.

## Deployment settings

Set `APP_PUBLIC_BASE_URL` on the backend to the deployed Angular base URL, for example `https://forms.example.com`. The backend uses this value to generate public URLs and iframe snippets. Configure the Angular production build to call the deployed API (the existing project currently uses relative `/api` paths, so deploy Angular and Spring Boot behind the same domain/reverse proxy, or add an Angular API base URL configuration and matching CORS settings).

The website hosting the Angular application must allow the intended parent website to frame it. Configure the web server/CDN response header `Content-Security-Policy` with a restrictive `frame-ancestors` allowlist containing the parent domains that are permitted to embed forms. Do not use `X-Frame-Options: DENY` or `SAMEORIGIN` if cross-site embedding is required. Avoid `frame-ancestors *` in production.

Use HTTPS in production. Configure the backend JWT secret through an environment variable and use a production database with schema migrations rather than relying on the development H2 database. Do not expose database credentials in Angular.

## Current submission behavior

The embedded form posts to `POST /api/public/forms/{publicId}/submissions`. The server validates the values against the form's rules and stores them in `form_submission`. Owners see them under **Submissions** (with CSV export). No e-mail notification is sent.
