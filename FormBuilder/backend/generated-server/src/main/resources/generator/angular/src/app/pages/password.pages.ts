import { HttpClient } from '@angular/common/http';
import { Component, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { AuthService, serverErrors } from '../core/auth';

/** Asks for a reset link; the answer is the same whether or not the address has an account. */
@Component({
  selector: 'app-forgot-password',
  imports: [FormsModule, RouterLink],
  template: ` <div class="auth-wrap">
    <form class="card auth-card" (ngSubmit)="submit()">
      <h1>Forgot password</h1>
      @if (sent()) {
        <div class="notice success" role="status">
          If an account exists for {{ email }}, a reset link has been sent. It expires in 60 minutes and works once.
        </div>
      } @else {
        <p class="sub">Enter your e-mail address and we will send you a link to choose a new password.</p>
        @if (error()) {
          <div class="notice error" role="alert">{{ error() }}</div>
        }
        <label class="field-label" for="e">E-mail</label>
        <input id="e" class="field" type="email" name="email" [(ngModel)]="email" required autocomplete="email" />
        <button class="btn primary" type="submit" [disabled]="busy() || !email" style="width:100%;justify-content:center">
          Send reset link
        </button>
      }
      <div class="auth-links"><a routerLink="/login">Back to sign in</a></div>
    </form>
  </div>`,
})
export class ForgotPasswordPage {
  private http = inject(HttpClient);
  email = '';
  busy = signal(false);
  sent = signal(false);
  error = signal('');

  submit() {
    this.busy.set(true);
    this.http.post('/api/auth/forgot-password', { email: this.email.trim() }).subscribe({
      next: () => {
        this.busy.set(false);
        this.sent.set(true);
      },
      error: e => {
        this.busy.set(false);
        this.error.set(serverErrors(e).message);
      },
    });
  }
}

/** /reset-password?token=… from the e-mail. */
@Component({
  selector: 'app-reset-password',
  imports: [FormsModule, RouterLink],
  template: ` <div class="auth-wrap">
    <form class="card auth-card" (ngSubmit)="submit()">
      <h1>Choose a new password</h1>
      @if (done()) {
        <div class="notice success" role="status">Your password has been changed. You can sign in now.</div>
        <a class="btn primary" routerLink="/login">Sign in</a>
      } @else if (!token()) {
        <div class="notice error" role="alert">This link is incomplete. Ask for a new reset link.</div>
      } @else {
        @if (error()) {
          <div class="notice error" role="alert">{{ error() }}</div>
        }
        <label class="field-label" for="p1">New password</label>
        <input id="p1" class="field" type="password" name="p1" [(ngModel)]="p1" autocomplete="new-password" />
        <label class="field-label" for="p2">Confirm new password</label>
        <input id="p2" class="field" type="password" name="p2" [(ngModel)]="p2" autocomplete="new-password" />
        <button class="btn primary" type="submit" [disabled]="busy() || !p1" style="width:100%;justify-content:center">
          Save password
        </button>
      }
      <div class="auth-links"><a routerLink="/forgot-password">Request a new link</a><a routerLink="/login">Sign in</a></div>
    </form>
  </div>`,
})
export class ResetPasswordPage {
  private http = inject(HttpClient);
  token = input<string>();
  p1 = '';
  p2 = '';
  busy = signal(false);
  done = signal(false);
  error = signal('');

  submit() {
    if (this.p1 !== this.p2) {
      this.error.set('The passwords do not match.');
      return;
    }
    this.busy.set(true);
    this.http.post('/api/auth/reset-password', { token: this.token(), newPassword: this.p1 }).subscribe({
      next: () => {
        this.busy.set(false);
        this.done.set(true);
      },
      error: e => {
        this.busy.set(false);
        const s = serverErrors(e);
        this.error.set(Object.values(s.fields)[0] ?? s.message);
      },
    });
  }
}

/** /verify-email?token=… from the e-mail. */
@Component({
  selector: 'app-verify-email',
  imports: [RouterLink],
  template: ` <div class="auth-wrap">
    <div class="card auth-card">
      <h1>E-mail verification</h1>
      @if (state() === 'busy') {
        <p class="sub">Verifying…</p>
      }
      @if (state() === 'ok') {
        <div class="notice success" role="status">Your e-mail address is verified. You can sign in now.</div>
      }
      @if (state() === 'error') {
        <div class="notice error" role="alert">{{ error() }}</div>
      }
      <a class="btn primary" routerLink="/login">Sign in</a>
    </div>
  </div>`,
})
export class VerifyEmailPage {
  private http = inject(HttpClient);
  token = input<string>();
  state = signal<'busy' | 'ok' | 'error'>('busy');
  error = signal('');

  ngOnInit() {
    this.http.post('/api/auth/verify-email', { token: this.token() }).subscribe({
      next: () => this.state.set('ok'),
      error: e => {
        this.error.set(serverErrors(e).message);
        this.state.set('error');
      },
    });
  }
}

/** Every role changes its own password here; the current password is required. */
@Component({
  selector: 'app-change-password',
  imports: [FormsModule],
  template: ` <div class="page-head">
      <div>
        <h1>Change password</h1>
        <p class="sub">You need your current password.</p>
      </div>
    </div>
    <form class="card" style="max-width:460px" (ngSubmit)="submit()">
      @if (error()) {
        <div class="notice error" role="alert">{{ error() }}</div>
      }
      @if (done()) {
        <div class="notice success" role="status">Your password has been changed.</div>
      }
      <label class="field-label" for="c">Current password</label>
      <input
        id="c"
        class="field"
        type="password"
        name="current"
        [(ngModel)]="current"
        autocomplete="current-password"
        style="margin-bottom:10px"
      />
      <label class="field-label" for="n1">New password</label>
      <input id="n1" class="field" type="password" name="n1" [(ngModel)]="n1" autocomplete="new-password" style="margin-bottom:10px" />
      <label class="field-label" for="n2">Confirm new password</label>
      <input id="n2" class="field" type="password" name="n2" [(ngModel)]="n2" autocomplete="new-password" />
      <div class="actions" style="margin-top:16px">
        <button class="btn primary" type="submit" [disabled]="busy() || !current || !n1">Change password</button>
      </div>
    </form>`,
})
export class ChangePasswordPage {
  private http = inject(HttpClient);
  auth = inject(AuthService);
  current = '';
  n1 = '';
  n2 = '';
  busy = signal(false);
  done = signal(false);
  error = signal('');

  submit() {
    this.done.set(false);
    this.error.set('');
    if (this.n1 !== this.n2) {
      this.error.set('The new passwords do not match.');
      return;
    }
    this.busy.set(true);
    this.http.post('/api/auth/change-password', { currentPassword: this.current, newPassword: this.n1 }).subscribe({
      next: () => {
        this.busy.set(false);
        this.done.set(true);
        this.current = this.n1 = this.n2 = '';
      },
      error: e => {
        this.busy.set(false);
        const s = serverErrors(e);
        this.error.set(Object.values(s.fields)[0] ?? s.message);
      },
    });
  }
}
