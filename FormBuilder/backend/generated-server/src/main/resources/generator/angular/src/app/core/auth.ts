import { HttpClient, HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { ActivatedRouteSnapshot, CanActivateFn, Router } from '@angular/router';
import { Observable, catchError, map, of, tap, throwError } from 'rxjs';

const TOKEN_KEY = 'app_token';

export type Role = 'SUPER_ADMIN' | 'ADMIN' | 'USER';
export type Portal = 'user' | 'admin' | 'super-admin';
export interface Me {
  id: number;
  email: string;
  firstName: string | null;
  lastName: string | null;
  mobile: string | null;
  role: Role;
  roles: string[];
  createdAt: string | null;
}

/** Session of the signed-in person. The token is a JWT issued by POST /api/auth/login. */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private http = inject(HttpClient);
  private router = inject(Router);
  readonly token = signal<string | null>(read());
  readonly me = signal<Me | null>(null);
  readonly settings = signal<Record<string, string>>({});
  readonly role = computed(() => this.me()?.role ?? null);
  readonly isAdmin = computed(() => this.role() === 'ADMIN' || this.role() === 'SUPER_ADMIN');
  readonly isSuperAdmin = computed(() => this.role() === 'SUPER_ADMIN');

  loadSettings(): Observable<Record<string, string>> {
    return this.http.get<Record<string, string>>('/api/settings/public').pipe(
      tap(s => this.settings.set(s)),
      catchError(() => of({})),
    );
  }

  flag(key: string) {
    return this.settings()[key] === 'true';
  }

  login(email: string, password: string, portal: Portal): Observable<Me> {
    return this.http.post<{ token: string; user: Me }>('/api/auth/login', { email, password, portal }).pipe(
      tap(r => {
        this.token.set(r.token);
        this.me.set(r.user);
        try {
          localStorage.setItem(TOKEN_KEY, r.token);
        } catch {
          /* ignore */
        }
      }),
      map(r => r.user),
    );
  }

  restore(): Observable<boolean> {
    if (!this.token()) return of(false);
    if (this.me()) return of(true);
    return this.http.get<Me>('/api/auth/me').pipe(
      tap(m => this.me.set(m)),
      map(() => true),
      catchError(() => {
        this.clear();
        return of(false);
      }),
    );
  }

  /** The landing page of the signed-in role. */
  home(): string {
    const r = this.role();
    return r === 'SUPER_ADMIN' ? '/super-admin' : r === 'ADMIN' ? '/admin' : '/';
  }

  loginPage(): string {
    const r = this.role();
    return r === 'SUPER_ADMIN' ? '/super-admin/login' : r === 'ADMIN' ? '/admin/login' : '/login';
  }

  logout() {
    const target = this.loginPage();
    if (this.token()) this.http.post('/api/auth/logout', {}).subscribe({ error: () => undefined });
    this.clear();
    this.router.navigateByUrl(target);
  }

  clear() {
    this.token.set(null);
    this.me.set(null);
    try {
      localStorage.removeItem(TOKEN_KEY);
    } catch {
      /* ignore */
    }
  }
}

function read(): string | null {
  try {
    return localStorage.getItem(TOKEN_KEY);
  } catch {
    return null;
  }
}

export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthService);
  const t = auth.token();
  const r = t && req.url.startsWith('/api') ? req.clone({ setHeaders: { Authorization: `Bearer ${t}` } }) : req;
  return next(r).pipe(
    catchError((e: HttpErrorResponse) => {
      if (e.status === 401 && t && !req.url.startsWith('/api/auth/')) auth.logout();
      return throwError(() => e);
    }),
  );
};

/** Signed-in users only. */
export const authGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  return auth.restore().pipe(map(ok => ok || router.parseUrl('/login')));
};

/** Sign-in pages: someone already signed in goes to their dashboard. */
export const guestGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  return auth.restore().pipe(map(ok => (ok ? router.parseUrl(auth.home()) : true)));
};

/** Routes with data.roles: only those roles. This is a convenience only; the server enforces every permission. */
export const roleGuard: CanActivateFn = (route: ActivatedRouteSnapshot) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  const roles = (route.data['roles'] ?? []) as Role[];
  return auth.restore().pipe(map(ok => (ok && roles.includes(auth.role()!) ? true : router.parseUrl(ok ? auth.home() : '/login'))));
};

/** Turns a Spring Boot error response into a message and per-field errors. */
export function serverErrors(e: unknown): { message: string; fields: Record<string, string> } {
  const err = e as HttpErrorResponse;
  if (err?.status === 0) return { message: 'Cannot reach the server. Is the Spring Boot backend running on port 8080?', fields: {} };
  const body = err?.error ?? {};
  const fields: Record<string, string> = {};
  for (const fe of (body.fieldErrors ?? []) as { field: string; message: string }[]) fields[fe.field] = fe.message;
  const message =
    Object.keys(fields).length && !body.message
      ? 'Please correct the highlighted fields.'
      : body.message && body.message !== 'error.http.403'
        ? body.message
        : body.detail || body.title || `Request failed (${err?.status ?? 'unknown error'}).`;
  return { message: err?.status === 403 && !body.detail ? 'You do not have permission to do this.' : message, fields };
}
