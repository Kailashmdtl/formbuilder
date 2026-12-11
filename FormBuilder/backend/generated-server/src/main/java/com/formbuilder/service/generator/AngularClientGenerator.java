package com.formbuilder.service.generator;

import com.formbuilder.service.generator.spec.AppSpec;
import com.formbuilder.service.generator.spec.AppSpec.FieldSpec;
import com.formbuilder.service.generator.spec.AppSpec.FormSpec;
import com.formbuilder.service.generator.spec.Naming;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Generates a standalone Angular application with one list screen and one create/edit screen per form.
 * Screens, models, services and validators are generated from the application JSON (not interpreted at run time).
 */
public final class AngularClientGenerator {

    private AngularClientGenerator() {}

    static final List<String> STATIC_FILES = List.of(
        "package.json",
        "angular.json",
        "tsconfig.json",
        "tsconfig.app.json",
        "proxy.conf.json",
        "src/index.html",
        "src/main.ts",
        "src/styles.css",
        "src/app/app.config.ts",
        "src/app/app.ts",
        "src/app/core/auth.ts",
        "src/app/core/api.ts",
        "src/app/core/ui.ts",
        "src/app/pages/shell.ts",
        "src/app/pages/login.page.ts",
        "src/app/pages/register.page.ts",
        "src/app/pages/password.pages.ts",
        "src/app/pages/profile.page.ts",
        "src/app/pages/user-dashboard.page.ts",
        "src/app/pages/submissions.page.ts",
        "src/app/pages/submission-detail.page.ts",
        "src/app/pages/admin-dashboard.page.ts",
        "src/app/pages/super-admin.pages.ts",
        "src/app/pages/users.page.ts"
    );

    /** Writes all files into {@code dir} and returns the relative paths written. */
    public static List<String> generate(AppSpec spec, Path dir) throws IOException {
        Map<String, String> files = render(spec);
        for (var e : files.entrySet()) {
            Path target = dir.resolve(e.getKey()).normalize();
            if (!target.startsWith(dir.normalize())) throw new IOException("Refusing to write outside the workspace: " + e.getKey());
            Files.createDirectories(target.getParent());
            Files.writeString(target, e.getValue(), StandardCharsets.UTF_8);
        }
        return new ArrayList<>(files.keySet());
    }

    /** Renders every file in memory: path → content. */
    public static Map<String, String> render(AppSpec spec) throws IOException {
        Map<String, String> files = new LinkedHashMap<>();
        String title = spec.application().name();
        for (String f : STATIC_FILES) {
            String content = resource(f)
                .replace("{{APP_TITLE}}", f.endsWith(".html") || f.endsWith(".ts") ? html(title) : title)
                .replace("{{NPM_NAME}}", Naming.kebab(spec.application().baseName()));
            files.put(f, content);
        }
        files.put(".gitignore", resource("gitignore.txt"));
        files.put("src/app/forms.ts", nav(spec));
        files.put("src/app/app.routes.ts", routes(spec));
        for (FormSpec form : spec.forms()) {
            String base = "src/app/entities/" + form.routePath() + "/" + form.routePath();
            files.put(base + ".model.ts", model(form));
            files.put(base + ".service.ts", service(form));
            files.put(base + "-form.ts", form(spec, form));
        }
        return files;
    }

    // ---------------------------------------------------------------- app-level files

    private static String nav(AppSpec spec) {
        StringBuilder sb = new StringBuilder(
            "/** The forms of this application: key (route path) and name. */\nexport const FORMS: { key: string; name: string }[] = [\n"
        );
        for (FormSpec f : spec.forms())
            sb.append("  { key: ").append(ts(f.routePath())).append(", name: ").append(ts(f.name())).append(" },\n");
        return sb.append("];\n").toString();
    }

    private static String routes(AppSpec spec) {
        StringBuilder imports = new StringBuilder();
        StringBuilder children = new StringBuilder();
        imports.append("import { Routes } from '@angular/router';\n");
        imports.append("import { authGuard, guestGuard, roleGuard } from './core/auth';\n");
        imports.append("import { Shell } from './pages/shell';\n");
        imports.append("import { LoginPage } from './pages/login.page';\n");
        imports.append("import { RegisterPage } from './pages/register.page';\n");
        imports.append(
            "import { ChangePasswordPage, ForgotPasswordPage, ResetPasswordPage, VerifyEmailPage } from './pages/password.pages';\n"
        );
        imports.append("import { ProfilePage } from './pages/profile.page';\n");
        imports.append("import { UserDashboardPage } from './pages/user-dashboard.page';\n");
        imports.append("import { SubmissionsPage } from './pages/submissions.page';\n");
        imports.append("import { SubmissionDetailPage } from './pages/submission-detail.page';\n");
        imports.append("import { AdminDashboardPage } from './pages/admin-dashboard.page';\n");
        imports.append(
            "import { AdminsPage, AuditPage, FormsAdminPage, SettingsPage, SuperAdminDashboardPage } from './pages/super-admin.pages';\n"
        );
        imports.append("import { UsersPage } from './pages/users.page';\n");
        for (FormSpec f : spec.forms()) {
            String e = f.entityName(),
                p = f.routePath();
            imports
                .append("import { ")
                .append(e)
                .append("FormPage } from './entities/")
                .append(p)
                .append('/')
                .append(p)
                .append("-form';\n");
            children.append("      { path: 'forms/").append(p).append("', component: ").append(e).append("FormPage },\n");
            children.append("      { path: 'forms/").append(p).append("/:id/edit', component: ").append(e).append("FormPage },\n");
        }
        return (
            imports +
            "\nconst ADMIN = ['ADMIN', 'SUPER_ADMIN'], SUPER = ['SUPER_ADMIN'];\n\n" +
            "export const routes: Routes = [\n" +
            "  { path: 'login', component: LoginPage, canActivate: [guestGuard], data: { portal: 'user' } },\n" +
            "  { path: 'admin/login', component: LoginPage, canActivate: [guestGuard], data: { portal: 'admin' } },\n" +
            "  { path: 'super-admin/login', component: LoginPage, canActivate: [guestGuard], data: { portal: 'super-admin' } },\n" +
            "  { path: 'register', component: RegisterPage, canActivate: [guestGuard] },\n" +
            "  { path: 'forgot-password', component: ForgotPasswordPage },\n" +
            "  { path: 'reset-password', component: ResetPasswordPage },\n" +
            "  { path: 'verify-email', component: VerifyEmailPage },\n" +
            "  {\n    path: '',\n    component: Shell,\n    canActivate: [authGuard],\n    children: [\n" +
            "      { path: '', pathMatch: 'full', component: UserDashboardPage },\n" +
            "      { path: 'profile', component: ProfilePage },\n" +
            "      { path: 'change-password', component: ChangePasswordPage },\n" +
            "      { path: 'submissions', component: SubmissionsPage },\n" +
            "      { path: 'submissions/:id', component: SubmissionDetailPage },\n" +
            "      { path: 'admin', component: AdminDashboardPage, canActivate: [roleGuard], data: { roles: ADMIN } },\n" +
            "      { path: 'users', component: UsersPage, canActivate: [roleGuard], data: { roles: ADMIN } },\n" +
            "      { path: 'super-admin', component: SuperAdminDashboardPage, canActivate: [roleGuard], data: { roles: SUPER } },\n" +
            "      { path: 'super-admin/admins', component: AdminsPage, canActivate: [roleGuard], data: { roles: SUPER } },\n" +
            "      { path: 'super-admin/forms', component: FormsAdminPage, canActivate: [roleGuard], data: { roles: SUPER } },\n" +
            "      { path: 'super-admin/settings', component: SettingsPage, canActivate: [roleGuard], data: { roles: SUPER } },\n" +
            "      { path: 'audit', component: AuditPage, canActivate: [roleGuard], data: { roles: ADMIN } },\n" +
            children +
            "    ],\n  },\n  { path: '**', redirectTo: '' },\n];\n"
        );
    }

    // ---------------------------------------------------------------- per-entity files

    private static String model(FormSpec form) {
        StringBuilder sb = new StringBuilder(
            "/** Record of the form \"" + comment(form.name()) + "\" as returned by " + form.apiPath() + ". */\n"
        );
        sb.append("export interface ").append(form.entityName()).append(" {\n  id?: number;\n");
        for (FieldSpec f : form.fields()) {
            switch (f.javaType()) {
                case "BigDecimal" -> sb.append("  ").append(f.name()).append("?: number | null;\n");
                case "Boolean" -> sb.append("  ").append(f.name()).append("?: boolean | null;\n");
                case "AnyBlob" -> sb.append("  ")
                    .append(f.name())
                    .append("?: string | null;\n  ")
                    .append(f.name())
                    .append("ContentType?: string | null;\n");
                case "Relationship" -> sb.append("  ").append(f.name()).append("?: { id: number; [key: string]: unknown } | null;\n");
                default -> sb.append("  ").append(f.name()).append("?: string | null;\n");
            }
        }
        return sb.append("}\n").toString();
    }

    private static String service(FormSpec form) {
        String e = form.entityName(),
            p = form.routePath();
        return (
            "import { HttpClient } from '@angular/common/http';\n" +
            "import { Injectable, inject } from '@angular/core';\n" +
            "import { map } from 'rxjs';\n" +
            "import { SubmissionView } from '../../core/api';\n" +
            "import { " +
            e +
            " } from './" +
            p +
            ".model';\n\n" +
            "/** Submissions of the form \"" +
            comment(form.name()) +
            "\"; the server checks ownership and administrator permissions. */\n" +
            "@Injectable({ providedIn: 'root' })\n" +
            "export class " +
            e +
            "Service {\n" +
            "  private http = inject(HttpClient);\n" +
            "  readonly formKey = " +
            ts(p) +
            ";\n\n" +
            "  /** Loads a submission and returns its data with the submission id. */\n" +
            "  find(id: number | string) {\n" +
            "    return this.http.get<SubmissionView>(`/api/submissions/${id}`).pipe(map(v => ({ ...(v.data as " +
            e +
            "), id: v.id })));\n  }\n" +
            "  create(body: " +
            e +
            ") { return this.http.post<SubmissionView>(`/api/forms/${this.formKey}/submissions`, body); }\n" +
            "  update(id: number | string, body: " +
            e +
            ") { return this.http.put<SubmissionView>(`/api/submissions/${id}`, body); }\n" +
            "  /** Records that may be linked from other forms (users see only their own). */\n" +
            "  options() { return this.http.get<{ id: number; label: string }[]>(`/api/forms/${this.formKey}/options`); }\n" +
            "}\n"
        );
    }

    private static String form(AppSpec spec, FormSpec form) {
        String e = form.entityName(),
            p = form.routePath();
        List<FormSpec> targets = form
            .fields()
            .stream()
            .filter(FieldSpec::isRelationship)
            .map(f ->
                spec
                    .forms()
                    .stream()
                    .filter(t -> t.entityName().equals(f.reference().entityName()))
                    .findFirst()
                    .orElseThrow()
            )
            .distinct()
            .toList();

        StringBuilder imports = new StringBuilder();
        imports.append("import { Component, effect, inject, input, signal } from '@angular/core';\n");
        imports.append("import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';\n");
        imports.append("import { Router, RouterLink } from '@angular/router';\n");
        imports.append("import { serverErrors } from '../../core/auth';\n");
        imports.append("import { ").append(e).append(" } from './").append(p).append(".model';\n");
        imports.append("import { ").append(e).append("Service } from './").append(p).append(".service';\n");
        for (FormSpec t : targets) {
            if (t.entityName().equals(e)) continue;
            imports
                .append("import { ")
                .append(t.entityName())
                .append("Service } from '../")
                .append(t.routePath())
                .append('/')
                .append(t.routePath())
                .append(".service';\n");
        }

        // metadata used for error messages and visibility rules
        StringBuilder meta = new StringBuilder("const META: Record<string, { label: string; pattern?: string }> = {\n");
        StringBuilder rules = new StringBuilder("const RULES: { field: string; when: string; equals: string }[] = [\n");
        StringBuilder controls = new StringBuilder();
        StringBuilder template = new StringBuilder();
        StringBuilder payload = new StringBuilder();
        StringBuilder load = new StringBuilder();
        StringBuilder refFields = new StringBuilder();
        StringBuilder refLoads = new StringBuilder();

        for (FieldSpec f : form.fields()) {
            String n = f.name();
            meta.append("  ").append(n).append(": { label: ").append(ts(f.label()));
            if (f.patternMessage() != null) meta.append(", pattern: ").append(ts(f.patternMessage()));
            meta.append(" },\n");
            if (f.conditionField() != null) {
                rules
                    .append("  { field: ")
                    .append(ts(n))
                    .append(", when: ")
                    .append(ts(f.conditionField()))
                    .append(", equals: ")
                    .append(ts(f.conditionValue()))
                    .append(" },\n");
            }
            controls
                .append("    ")
                .append(n)
                .append(": new FormControl<")
                .append(controlType(f))
                .append(">(")
                .append(initial(f))
                .append(", ")
                .append(validators(f))
                .append("),\n");
            if ("AnyBlob".equals(f.javaType())) controls
                .append("    ")
                .append(n)
                .append("ContentType: new FormControl<string | null>(null),\n");
            payload.append(payloadLine(f));
            load.append(loadLine(f));
            if (f.isRelationship()) {
                String target = f.reference().entityName();
                refFields.append("  ").append(n).append("Options = signal<{ id: number; label: string }[]>([]);\n");
                String svc = target.equals(e) ? "this.service" : "inject(" + target + "Service)";
                refLoads
                    .append("    ")
                    .append(svc)
                    .append(".options().subscribe({\n")
                    .append("      next: list => this.")
                    .append(n)
                    .append("Options.set(list),\n")
                    .append("      error: err => this.error.set(serverErrors(err).message),\n    });\n");
            }
            template.append(fieldTemplate(f));
        }
        meta.append("};\n");
        rules.append("];\n");

        return (
            imports +
            "\n" +
            meta +
            rules +
            "\n" +
            "function blank(v: unknown) { return v === null || v === undefined || v === ''; }\n" +
            "function toLocalInput(iso: string | null | undefined) {\n" +
            "  if (!iso) return null;\n" +
            "  const d = new Date(iso);\n" +
            "  const pad = (x: number) => String(x).padStart(2, '0');\n" +
            "  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;\n}\n\n" +
            "@Component({\n  selector: 'app-" +
            p +
            "-form',\n  imports: [ReactiveFormsModule, RouterLink],\n  template: `\n" +
            "    <div class=\"page-head\">\n" +
            "      <div>\n" +
            "        <h1>" +
            html(form.name()) +
            "</h1>\n" +
            (form.description() == null || form.description().isBlank()
                ? ""
                : "        <p class=\"sub\">" + html(form.description()) + "</p>\n") +
            "      </div>\n" +
            "      <a class=\"btn\" routerLink=\"/submissions\" [queryParams]=\"{ form: '" +
            p +
            "' }\">My submissions</a>\n" +
            "    </div>\n" +
            "    @if (error()) { <div class=\"notice error\" role=\"alert\">{{ error() }}</div> }\n" +
            "    @if (saved()) { <div class=\"notice success\" role=\"status\">{{ saved() }}</div> }\n" +
            "    <form class=\"card\" [formGroup]=\"form\" (ngSubmit)=\"save()\" novalidate>\n" +
            "      <div class=\"fields\">\n" +
            template +
            "      </div>\n" +
            "      <div class=\"actions\" style=\"margin-top:18px\">\n" +
            "        <button class=\"btn primary\" type=\"submit\" [disabled]=\"busy()\">{{ busy() ? 'Saving…' : (editId() ? 'Update' : submitLabel) }}</button>\n" +
            "        <a class=\"btn\" routerLink=\"/submissions\">Cancel</a>\n" +
            "      </div>\n" +
            "    </form>`,\n})\n" +
            "export class " +
            e +
            "FormPage {\n" +
            "  private service = inject(" +
            e +
            "Service);\n" +
            "  private router = inject(Router);\n" +
            "  /** Route parameter of /" +
            p +
            "/:id/edit. */\n" +
            "  id = input<string>();\n" +
            "  editId = signal<number | null>(null);\n" +
            "  busy = signal(false);\n" +
            "  submitted = signal(false);\n" +
            "  error = signal('');\n" +
            "  saved = signal('');\n" +
            "  serverFieldErrors = signal<Record<string, string>>({});\n" +
            "  hidden = signal<Set<string>>(new Set());\n" +
            "  readonly submitLabel = " +
            ts(form.submitLabel()) +
            ";\n" +
            refFields +
            "  form = new FormGroup({\n" +
            controls +
            "  });\n\n" +
            "  constructor() {\n" +
            refLoads +
            "    this.form.valueChanges.subscribe(() => this.applyRules());\n" +
            "    this.applyRules();\n" +
            "    effect(() => {\n" +
            "      const id = this.id();\n" +
            "      if (!id) return;\n" +
            "      this.editId.set(Number(id));\n" +
            "      this.service.find(id).subscribe({\n" +
            "        next: r => { this.form.patchValue({\n" +
            load +
            "        }); this.applyRules(); },\n" +
            "        error: err => this.error.set(serverErrors(err).message),\n" +
            "      });\n" +
            "    });\n" +
            "  }\n\n" +
            "  isVisible(name: string) { return !this.hidden().has(name); }\n\n" +
            "  /** \"Show when\" rules from the form designer: hidden fields are disabled, so they are not validated or sent. */\n" +
            "  private applyRules() {\n" +
            "    const values = this.form.getRawValue() as Record<string, unknown>;\n" +
            "    const hidden = new Set<string>();\n" +
            "    for (const r of RULES) if (String(values[r.when] ?? '') !== r.equals) hidden.add(r.field);\n" +
            "    for (const r of RULES) {\n" +
            "      const c = this.form.get(r.field);\n" +
            "      if (!c) continue;\n" +
            "      if (hidden.has(r.field) && c.enabled) c.disable({ emitEvent: false });\n" +
            "      if (!hidden.has(r.field) && c.disabled) c.enable({ emitEvent: false });\n" +
            "    }\n" +
            "    const prev = this.hidden();\n" +
            "    if (prev.size !== hidden.size || [...hidden].some(x => !prev.has(x))) this.hidden.set(hidden);\n" +
            "  }\n\n" +
            "  invalid(name: string) { return this.errors(name).length > 0; }\n\n" +
            "  errors(name: string): string[] {\n" +
            "    const out: string[] = [];\n" +
            "    const server = this.serverFieldErrors()[name];\n" +
            "    if (server) out.push(server);\n" +
            "    const c = this.form.get(name);\n" +
            "    if (!c || !c.errors || !(c.touched || this.submitted())) return out;\n" +
            "    const m = META[name], e = c.errors;\n" +
            "    if (e['required']) out.push(`${m.label} is required.`);\n" +
            "    if (e['minlength']) out.push(`${m.label} must be at least ${e['minlength'].requiredLength} characters.`);\n" +
            "    if (e['maxlength']) out.push(`${m.label} must be at most ${e['maxlength'].requiredLength} characters.`);\n" +
            "    if (e['min']) out.push(`${m.label} must be at least ${e['min'].min}.`);\n" +
            "    if (e['max']) out.push(`${m.label} must be at most ${e['max'].max}.`);\n" +
            "    if (e['pattern']) out.push(m.pattern ?? 'Value does not match the required format.');\n" +
            "    if (e['fileSize']) out.push(`${m.label} must be smaller than 5 MB.`);\n" +
            "    return out;\n" +
            "  }\n\n" +
            "  onFile(name: string, event: Event) {\n" +
            "    const file = (event.target as HTMLInputElement).files?.[0];\n" +
            "    const c = this.form.get(name)!, type = this.form.get(name + 'ContentType')!;\n" +
            "    c.markAsTouched();\n" +
            "    if (!file) { c.setValue(null); type.setValue(null); return; }\n" +
            "    if (file.size > 5 * 1024 * 1024) { c.setValue(null); c.setErrors({ fileSize: true }); return; }\n" +
            "    const reader = new FileReader();\n" +
            "    reader.onload = () => { const s = String(reader.result); c.setValue(s.substring(s.indexOf(',') + 1)); type.setValue(file.type || 'application/octet-stream'); };\n" +
            "    reader.readAsDataURL(file);\n" +
            "  }\n\n" +
            "  save() {\n" +
            "    this.submitted.set(true);\n" +
            "    this.error.set('');\n" +
            "    this.saved.set('');\n" +
            "    this.serverFieldErrors.set({});\n" +
            "    if (this.form.invalid) { this.form.markAllAsTouched(); this.error.set('Please fix the highlighted fields.'); return; }\n" +
            "    const v = this.form.value as Record<string, any>;\n" +
            "    const body: " +
            e +
            " = {\n" +
            "      id: this.editId() ?? undefined,\n" +
            payload +
            "    };\n" +
            "    this.busy.set(true);\n" +
            "    const id = this.editId();\n" +
            "    const request = id ? this.service.update(id, body) : this.service.create(body);\n" +
            "    request.subscribe({\n" +
            "      next: r => {\n" +
            "        this.busy.set(false);\n" +
            "        this.router.navigate(['/submissions', r.id], { state: { saved: true } });\n" +
            "      },\n" +
            "      error: err => {\n" +
            "        this.busy.set(false);\n" +
            "        const s = serverErrors(err);\n" +
            "        this.error.set(s.message);\n" +
            "        this.serverFieldErrors.set(s.fields);\n" +
            "      },\n" +
            "    });\n" +
            "  }\n" +
            "}\n"
        );
    }

    // ---------------------------------------------------------------- field helpers

    private static String controlType(FieldSpec f) {
        return switch (f.javaType()) {
            case "BigDecimal", "Relationship" -> "number | null";
            case "Boolean" -> "boolean | null";
            default -> "string | null";
        };
    }

    private static String initial(FieldSpec f) {
        String d = f.defaultValue() == null ? "" : f.defaultValue();
        return switch (f.javaType()) {
            case "Boolean" -> "true".equalsIgnoreCase(d) ? "true" : "false";
            case "BigDecimal" -> d.matches("-?\\d+(\\.\\d+)?") ? d : "null";
            case "Relationship", "AnyBlob" -> "null";
            case "LocalDate" -> d.matches("\\d{4}-\\d{2}-\\d{2}") ? ts(d) : "null";
            case "Instant" -> "null";
            default -> d.isEmpty() ? "null" : ts(d);
        };
    }

    private static String validators(FieldSpec f) {
        List<String> v = new ArrayList<>();
        if (f.required()) v.add("Boolean".equals(f.javaType()) ? "Validators.requiredTrue" : "Validators.required");
        if ("String".equals(f.javaType())) {
            if (f.minLength() != null && f.minLength() > 0) v.add("Validators.minLength(" + f.minLength() + ")");
            if (f.maxLength() != null) v.add("Validators.maxLength(" + f.maxLength() + ")");
            if (f.pattern() != null) v.add("Validators.pattern(new RegExp(" + ts(f.pattern()) + "))");
        }
        if ("BigDecimal".equals(f.javaType())) {
            if (f.min() != null) v.add("Validators.min(" + f.min().toPlainString() + ")");
            if (f.max() != null) v.add("Validators.max(" + f.max().toPlainString() + ")");
        }
        return "[" + String.join(", ", v) + "]";
    }

    private static String payloadLine(FieldSpec f) {
        String n = f.name(),
            v = "v['" + n + "']";
        return switch (f.javaType()) {
            case "BigDecimal" -> "      " + n + ": blank(" + v + ") ? null : Number(" + v + "),\n";
            case "Boolean" -> "      " + n + ": " + v + " == null ? null : !!" + v + ",\n";
            case "Instant" -> "      " + n + ": blank(" + v + ") ? null : new Date(" + v + ").toISOString(),\n";
            case "Relationship" -> "      " + n + ": blank(" + v + ") ? null : { id: Number(" + v + ") },\n";
            case "AnyBlob" -> "      " +
                n +
                ": blank(" +
                v +
                ") ? null : " +
                v +
                ",\n      " +
                n +
                "ContentType: blank(" +
                v +
                ") ? null : v['" +
                n +
                "ContentType'],\n";
            default -> "      " + n + ": blank(" + v + ") ? null : String(" + v + "),\n";
        };
    }

    private static String loadLine(FieldSpec f) {
        String n = f.name();
        return switch (f.javaType()) {
            case "Instant" -> "          " + n + ": toLocalInput(r." + n + "),\n";
            case "Relationship" -> "          " + n + ": r." + n + "?.id ?? null,\n";
            case "AnyBlob" -> "          " +
                n +
                ": r." +
                n +
                " ?? null,\n          " +
                n +
                "ContentType: r." +
                n +
                "ContentType ?? null,\n";
            default -> "          " + n + ": r." + n + " ?? null,\n";
        };
    }

    private static String fieldTemplate(FieldSpec f) {
        String n = f.name(),
            id = "f-" + n;
        String cls = "half".equals(f.layout()) ? "half" : "third".equals(f.layout()) ? "third" : "full";
        String req = f.required() ? " <span class=\"req\">*</span>" : "";
        String label = "          <label class=\"field-label\" for=\"" + id + "\">" + html(f.label()) + req + "</label>\n";
        String ro = f.readonly() ? " readonly" : "";
        String ph = f.placeholder() == null || f.placeholder().isBlank() ? "" : " placeholder=\"" + html(f.placeholder()) + "\"";
        String invalid = " [class.invalid]=\"invalid('" + n + "')\"";
        StringBuilder sb = new StringBuilder();
        boolean conditional = f.conditionField() != null;
        if (conditional) sb.append("        @if (isVisible('").append(n).append("')) {\n");
        if ("hidden".equals(f.type())) {
            sb.append("        <input type=\"hidden\" formControlName=\"").append(n).append("\">\n");
            if (conditional) sb.append("        }\n");
            return sb.toString();
        }
        sb.append("        <div class=\"")
            .append(cls)
            .append(f.readonly() ? " readonly-group" : "")
            .append("\">\n");
        switch (f.type()) {
            case "textarea", "address" -> sb.append(label)
                .append("          <textarea class=\"field\" rows=\"3\" id=\"")
                .append(id)
                .append("\" formControlName=\"")
                .append(n)
                .append('"')
                .append(invalid)
                .append(ph)
                .append(ro)
                .append("></textarea>\n");
            case "checkbox" -> sb.append("          <label class=\"inline\" for=\"")
                .append(id)
                .append("\"><input type=\"checkbox\" id=\"")
                .append(id)
                .append("\" formControlName=\"")
                .append(n)
                .append('"')
                .append(ro.isEmpty() ? "" : " class=\"readonly\" tabindex=\"-1\"")
                .append("> ")
                .append(html(f.label()))
                .append(req)
                .append("</label>\n");
            case "radio" -> {
                sb.append("          <span class=\"field-label\" id=\"")
                    .append(id)
                    .append("\">")
                    .append(html(f.label()))
                    .append(req)
                    .append("</span>\n");
                sb.append("          <div role=\"radiogroup\" aria-labelledby=\"").append(id).append("\">\n");
                for (String o : f.options()) {
                    sb.append("            <label class=\"inline\"><input type=\"radio\" formControlName=\"")
                        .append(n)
                        .append("\" value=\"")
                        .append(html(o))
                        .append("\"> ")
                        .append(html(o))
                        .append("</label>\n");
                }
                sb.append("          </div>\n");
            }
            case "select" -> {
                sb.append(label)
                    .append("          <select class=\"field\" id=\"")
                    .append(id)
                    .append("\" formControlName=\"")
                    .append(n)
                    .append('"')
                    .append(invalid)
                    .append(">\n");
                sb.append("            <option [ngValue]=\"null\">")
                    .append(html(f.placeholder() == null || f.placeholder().isBlank() ? "Choose an option" : f.placeholder()))
                    .append("</option>\n");
                for (String o : f.options())
                    sb.append("            <option value=\"").append(html(o)).append("\">").append(html(o)).append("</option>\n");
                sb.append("          </select>\n");
            }
            case "reference" -> {
                sb.append(label)
                    .append("          <select class=\"field\" id=\"")
                    .append(id)
                    .append("\" formControlName=\"")
                    .append(n)
                    .append('"')
                    .append(invalid)
                    .append(">\n");
                sb.append("            <option [ngValue]=\"null\">Choose…</option>\n");
                sb.append("            @for (o of ")
                    .append(n)
                    .append("Options(); track o.id) { <option [ngValue]=\"o.id\">{{ o.label }}</option> }\n");
                sb.append("          </select>\n");
            }
            case "file" -> sb.append(label)
                .append("          <input type=\"file\" class=\"field\" id=\"")
                .append(id)
                .append('"')
                .append(invalid)
                .append(" (change)=\"onFile('")
                .append(n)
                .append("', $event)\">\n")
                .append("          @if (form.value.")
                .append(n)
                .append(") { <div class=\"help\">A file is attached.</div> }\n");
            default -> {
                String type = switch (f.type()) {
                    case "number" -> "number";
                    case "email" -> "email";
                    case "password" -> "password";
                    case "phone" -> "tel";
                    case "date" -> "date";
                    case "datetime" -> "datetime-local";
                    default -> "text";
                };
                sb.append(label)
                    .append("          <input class=\"field\" type=\"")
                    .append(type)
                    .append("\" id=\"")
                    .append(id)
                    .append("\" formControlName=\"")
                    .append(n)
                    .append('"')
                    .append(invalid)
                    .append(ph)
                    .append(ro)
                    .append(">\n");
            }
        }
        if (f.helpText() != null && !f.helpText().isBlank()) sb.append("          <div class=\"help\">")
            .append(html(f.helpText()))
            .append("</div>\n");
        sb.append("          @for (m of errors('").append(n).append("'); track m) { <div class=\"err\" role=\"alert\">{{ m }}</div> }\n");
        sb.append("        </div>\n");
        if (conditional) sb.append("        }\n");
        return sb.toString();
    }

    // ---------------------------------------------------------------- escaping

    /** A double-quoted TypeScript string literal. */
    static String ts(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : Objects.requireNonNullElse(s, "").toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                case ' ' -> sb.append("\\u2028");
                case ' ' -> sb.append("\\u2029");
                default -> {
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
                }
            }
        }
        return sb.append('"').toString();
    }

    /**
     * Text placed in an Angular template inside a TypeScript template literal: escapes HTML, Angular
     * interpolation/control-flow characters and template-literal characters.
     */
    static String html(String s) {
        StringBuilder sb = new StringBuilder();
        for (char c : Objects.requireNonNullElse(s, "").toCharArray()) {
            switch (c) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append("&quot;");
                case '\'' -> sb.append("&#39;");
                case '{' -> sb.append("&#123;");
                case '}' -> sb.append("&#125;");
                case '@' -> sb.append("&#64;");
                case '`' -> sb.append("&#96;");
                case '$' -> sb.append("&#36;");
                case '\\' -> sb.append("&#92;");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String comment(String s) {
        return Objects.requireNonNullElse(s, "").replace("*/", "* /").replaceAll("[\\r\\n]+", " ");
    }

    private static String resource(String path) throws IOException {
        try (InputStream in = AngularClientGenerator.class.getResourceAsStream("/generator/angular/" + path)) {
            if (in == null) throw new IOException("Missing generator template " + path);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
