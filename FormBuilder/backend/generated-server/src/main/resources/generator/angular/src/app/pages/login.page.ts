import { Component, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { map } from 'rxjs';
import { AuthService, Portal, serverErrors } from '../core/auth';

/** One sign-in page per portal: /login (users), /admin/login and /super-admin/login. The server checks the portal matches the role. */
@Component({
  selector: 'app-login',
  imports: [FormsModule, RouterLink],
  template: ` <div class="auth-wrap">
    <form class="card auth-card" (ngSubmit)="submit()">
      <h1>{{ APP_TITLE }}</h1>
      <p class="sub">{{ heading() }}</p>
      <nav class="portal-tabs" aria-label="Sign-in portals">
        <a routerLink="/login" [class.active]="portal() === 'user'">User</a>
        <a routerLink="/admin/login" [class.active]="portal() === 'admin'">Admin</a>
        <a routerLink="/super-admin/login" [class.active]="portal() === 'super-admin'">Super Admin</a>
      </nav>
      @if (error()) {
        <div class="notice error" role="alert">{{ error() }}</div>
      }
      <label class="field-label" for="e">E-mail</label>
      <input id="e" class="field" type="email" name="email" [(ngModel)]="email" autocomplete="username" required />
      <label class="field-label" for="p">Password</label>
      <input id="p" class="field" type="password" name="password" [(ngModel)]="password" autocomplete="current-password" required />
      <button
        class="btn primary"
        type="submit"
        [disabled]="busy() || !email || !password"
        style="margin-top:8px;width:100%;justify-content:center"
      >
        {{ busy() ? 'Signing in…' : 'Sign in' }}
      </button>
      <div class="auth-links">
        @if (auth.flag('forgotPassword')) {
          <a routerLink="/forgot-password">Forgot password?</a>
        }
        @if (portal() === 'user' && auth.flag('registrationEnabled')) {
          <a routerLink="/register">Create an account</a>
        }
      </div>
    </form>
  </div>`,
})
export class LoginPage {
  auth = inject(AuthService);
  private router = inject(Router);
  portal = toSignal(inject(ActivatedRoute).data.pipe(map(d => (d['portal'] ?? 'user') as Portal)), { initialValue: 'user' as Portal });
  heading = computed(
    () =>
      ({
        user: 'Sign in to fill in forms and follow your submissions.',
        admin: 'Administrator sign-in.',
        'super-admin': 'Super Admin sign-in.',
      })[this.portal()],
  );
  email = '';
  password = '';
  busy = signal(false);
  error = signal('');

  constructor() {
    this.auth.loadSettings().subscribe();
  }

  submit() {
    this.busy.set(true);
    this.error.set('');
    this.auth.login(this.email.trim(), this.password, this.portal()).subscribe({
      next: () => {
        this.busy.set(false);
        this.router.navigateByUrl(this.auth.home());
      },
      error: e => {
        this.busy.set(false);
        this.error.set(serverErrors(e).message);
      },
    });
  }
}
