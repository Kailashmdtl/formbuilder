import { HttpClient, HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { Observable, catchError, map, of, tap } from 'rxjs';
import { Application, AuthResponse, FormDef, FormField, FormSummary, User } from './models';

const TOKEN_KEY = 'fb_token';

function readToken(): string | null {
  try { return localStorage.getItem(TOKEN_KEY); } catch { return null; }
}

/** "Authentication and user management" settings of a generated application. */
export interface AuthConfigResponse { values: Record<string, string>; defaults: Record<string, string>; choices: Record<string, string[]>; }

@Injectable({ providedIn: 'root' })
export class AuthService {
  private http = inject(HttpClient);
  private router = inject(Router);
  readonly token = signal<string | null>(readToken());
  readonly user = signal<User | null>(null);

  signup(body: { firstName: string; lastName: string; email: string; password: string }) {
    return this.http.post<AuthResponse>('/api/auth/signup', body).pipe(tap(r => this.accept(r)));
  }

  login(body: { email: string; password: string }) {
    return this.http.post<AuthResponse>('/api/auth/login', body).pipe(tap(r => this.accept(r)));
  }

  /** Loads the signed-in user for a stored token. */
  restore(): Observable<boolean> {
    if (!this.token()) return of(false);
    if (this.user()) return of(true);
    return this.http.get<User>('/api/auth/me').pipe(
      tap(u => this.user.set(u)),
      map(() => true),
      catchError(() => { this.clear(); return of(false); }),
    );
  }

  logout() {
    this.clear();
    this.router.navigateByUrl('/login');
  }

  clear() {
    this.token.set(null);
    this.user.set(null);
    try { localStorage.removeItem(TOKEN_KEY); } catch { /* ignore */ }
  }

  private accept(r: AuthResponse) {
    this.token.set(r.token);
    this.user.set(r.user);
    try { localStorage.setItem(TOKEN_KEY, r.token); } catch { /* ignore */ }
  }
}

export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthService);
  const t = auth.token();
  const isPublicFormRequest = req.url.includes('/api/public/forms/');
  const authed = t && req.url.startsWith('/api') && !isPublicFormRequest ? req.clone({ setHeaders: { Authorization: `Bearer ${t}` } }) : req;
  return next(authed).pipe(
    catchError((e: HttpErrorResponse) => {
      if (e.status === 401 && !isPublicFormRequest && !req.url.includes('/api/auth/login') && !req.url.includes('/api/auth/signup')) auth.logout();
      throw e;
    }),
  );
};

export const authGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  return auth.restore().pipe(map(ok => ok || router.parseUrl('/login')));
};

export const guestGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  return auth.restore().pipe(map(ok => (ok ? router.parseUrl('/apps') : true)));
};

export function errorMessage(e: unknown, fallback = 'Something went wrong. Please try again.'): string {
  const err = e as HttpErrorResponse;
  if (err?.status === 0) return 'Cannot reach the server. Is the Spring Boot backend running on port 8080?';
  const list = err?.error?.errors;
  if (Array.isArray(list) && list.length) return `${err.error.message ?? fallback} ${list.join(' ')}`;
  if (err?.status === 429 || err?.status === 409 || err?.status === 404) return err?.error?.detail || err?.error?.message || fallback;
  return err?.error?.message || err?.error?.detail || fallback;
}

export interface SpecResponse { spec: unknown; valid: boolean; errors: string[]; }
export interface ValidationResponse { valid: boolean; errors: string[]; jdl: string | null; }
export interface GenerationJob {
  id: string; status: 'QUEUED' | 'RUNNING' | 'SUCCEEDED' | 'FAILED'; step: string | null; verifyBuild: boolean; error: string | null;
  zipSize: number | null; createdAt: string; startedAt: string | null; finishedAt: string | null;
  log: string | null; jdl: string | null; specJson: string | null;
}
export interface Submission { id: number; data: Record<string, unknown>; submittedAt: string; }
export interface SubmissionPage { items: Submission[]; total: number; page: number; size: number; }

export interface FormPayload { name: string; attributes: unknown; fields: FormField[]; }
export interface PublishResult { publicId: string; publicUrl: string; embedCode: string; published: boolean; publishedAt: string; }

@Injectable({ providedIn: 'root' })
export class Api {
  private http = inject(HttpClient);

  applications() { return this.http.get<Application[]>('/api/applications'); }
  application(id: number | string) { return this.http.get<Application>(`/api/applications/${id}`); }
  createApplication(body: { name: string; description: string }) { return this.http.post<Application>('/api/applications', body); }
  deleteApplication(id: number) { return this.http.delete<void>(`/api/applications/${id}`); }

  forms(appId: number | string) { return this.http.get<FormSummary[]>(`/api/applications/${appId}/forms`); }
  createForm(appId: number | string, body: FormPayload) { return this.http.post<FormDef>(`/api/applications/${appId}/forms`, body); }
  form(id: number | string) { return this.http.get<FormDef>(`/api/forms/${id}`); }
  updateForm(id: number | string, body: FormPayload) { return this.http.put<FormDef>(`/api/forms/${id}`, body); }
  deleteForm(id: number) { return this.http.delete<void>(`/api/forms/${id}`); }
  publishForm(id: number | string) { return this.http.post<PublishResult>(`/api/forms/${id}/publish`, {}); }
  unpublishForm(id: number | string) { return this.http.post<void>(`/api/forms/${id}/unpublish`, {}); }
  publicForm(publicId: string) { return this.http.get<FormDef>(`/api/public/forms/${encodeURIComponent(publicId)}`); }
  submitPublicForm(publicId: string, data: Record<string, unknown>) {
    return this.http.post<Submission>(`/api/public/forms/${encodeURIComponent(publicId)}/submissions`, data);
  }
  submissions(formId: number | string, page = 0, size = 20) {
    return this.http.get<SubmissionPage>(`/api/forms/${formId}/submissions`, { params: { page, size } });
  }

  authConfig(appId: number | string) { return this.http.get<AuthConfigResponse>(`/api/applications/${appId}/auth-config`); }
  saveAuthConfig(appId: number | string, values: Record<string, string>) { return this.http.put<AuthConfigResponse>(`/api/applications/${appId}/auth-config`, values); }
  spec(appId: number | string) { return this.http.get<SpecResponse>(`/api/applications/${appId}/spec`); }
  jdl(appId: number | string) { return this.http.get(`/api/applications/${appId}/jdl`, { responseType: 'text' }); }
  schemaSql(appId: number | string) { return this.http.get(`/api/applications/${appId}/schema-mssql.sql`, { responseType: 'text' }); }
  validateSpec(json: string) {
    return this.http.post<ValidationResponse>('/api/generator/validate', json, { headers: { 'Content-Type': 'application/json' } });
  }
  startGeneration(appId: number | string, verifyBuild: boolean) {
    return this.http.post<GenerationJob>(`/api/applications/${appId}/generations`, { verifyBuild });
  }
  generations(appId: number | string) { return this.http.get<GenerationJob[]>(`/api/applications/${appId}/generations`); }
  generation(jobId: string) { return this.http.get<GenerationJob>(`/api/generations/${jobId}`); }
  deleteGeneration(jobId: string) { return this.http.delete<void>(`/api/generations/${jobId}`); }
  downloadGeneration(jobId: string) {
    return this.http.get(`/api/generations/${jobId}/download`, { responseType: 'blob', observe: 'response' });
  }
}
