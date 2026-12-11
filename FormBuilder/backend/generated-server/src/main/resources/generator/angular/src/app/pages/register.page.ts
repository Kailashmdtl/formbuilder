import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { AuthService, serverErrors } from '../core/auth';

@Component({
  selector: 'app-register',
  imports: [FormsModule, RouterLink],
  template: ` <div class="auth-wrap">
    @if (done()) {
      <div class="card auth-card">
        <h1>Account created</h1>
        @if (verify()) {
          <p>
            We sent a verification link to <b>{{ m.email }}</b
            >. Open it to activate your account, then sign in.
          </p>
        } @else {
          <p>Your account is ready.</p>
        }
        <a class="btn primary" routerLink="/login">Sign in</a>
      </div>
    } @else if (!auth.flag('registrationEnabled') && loaded()) {
      <div class="card auth-card">
        <h1>Registration closed</h1>
        <p class="sub">Accounts are created by an administrator.</p>
        <a routerLink="/login">Back to sign in</a>
      </div>
    } @else {
      <form class="card auth-card" style="max-width:460px" (ngSubmit)="submit()" novalidate>
        <h1>Create an account</h1>
        <p class="sub">{{ APP_TITLE }}</p>
        @if (error()) {
          <div class="notice error" role="alert">{{ error() }}</div>
        }
        <div class="fields">
          <div class="half">
            <label class="field-label" for="fn">First name <span class="req">*</span></label>
            <input
              id="fn"
              class="field"
              name="firstName"
              [(ngModel)]="m.firstName"
              [class.invalid]="fe()['firstName']"
              autocomplete="given-name"
            />
            @if (fe()['firstName']) {
              <div class="err">{{ fe()['firstName'] }}</div>
            }
          </div>
          <div class="half">
            <label class="field-label" for="ln">Last name <span class="req">*</span></label>
            <input
              id="ln"
              class="field"
              name="lastName"
              [(ngModel)]="m.lastName"
              [class.invalid]="fe()['lastName']"
              autocomplete="family-name"
            />
            @if (fe()['lastName']) {
              <div class="err">{{ fe()['lastName'] }}</div>
            }
          </div>
          <div>
            <label class="field-label" for="em">E-mail <span class="req">*</span></label>
            <input
              id="em"
              class="field"
              type="email"
              name="email"
              [(ngModel)]="m.email"
              [class.invalid]="fe()['email']"
              autocomplete="email"
            />
            @if (fe()['email']) {
              <div class="err">{{ fe()['email'] }}</div>
            }
          </div>
          @if (auth.settings()['mobileField'] !== 'hidden') {
            <div>
              <label class="field-label" for="mo"
                >Mobile
                @if (auth.settings()['mobileField'] === 'required') {
                  <span class="req">*</span>
                }
              </label>
              <input
                id="mo"
                class="field"
                type="tel"
                name="mobile"
                [(ngModel)]="m.mobile"
                [class.invalid]="fe()['mobile']"
                autocomplete="tel"
              />
              @if (fe()['mobile']) {
                <div class="err">{{ fe()['mobile'] }}</div>
              }
            </div>
          }
          <div class="half">
            <label class="field-label" for="pw">Password <span class="req">*</span></label>
            <input
              id="pw"
              class="field"
              type="password"
              name="password"
              [(ngModel)]="m.password"
              [class.invalid]="fe()['password']"
              autocomplete="new-password"
            />
            @if (fe()['password']) {
              <div class="err">{{ fe()['password'] }}</div>
            }
          </div>
          <div class="half">
            <label class="field-label" for="pw2">Confirm password <span class="req">*</span></label>
            <input
              id="pw2"
              class="field"
              type="password"
              name="confirmPassword"
              [(ngModel)]="m.confirmPassword"
              [class.invalid]="fe()['confirmPassword']"
              autocomplete="new-password"
            />
            @if (fe()['confirmPassword']) {
              <div class="err">{{ fe()['confirmPassword'] }}</div>
            }
          </div>
          <div class="help">{{ policy() }}</div>
          @if (auth.flag('termsRequired')) {
            <div>
              <label class="inline"
                ><input type="checkbox" name="acceptTerms" [(ngModel)]="m.acceptTerms" /> {{ auth.settings()['termsText'] }}</label
              >
              @if (fe()['acceptTerms']) {
                <div class="err">{{ fe()['acceptTerms'] }}</div>
              }
            </div>
          }
        </div>
        <button class="btn primary" type="submit" [disabled]="busy()" style="margin-top:16px;width:100%;justify-content:center">
          {{ busy() ? 'Creating…' : 'Create account' }}
        </button>
        <div class="auth-links"><a routerLink="/login">I already have an account</a></div>
      </form>
    }
  </div>`,
})
export class RegisterPage {
  auth = inject(AuthService);
  private http = inject(HttpClient);
  m = { firstName: '', lastName: '', email: '', mobile: '', password: '', confirmPassword: '', acceptTerms: false };
  busy = signal(false);
  error = signal('');
  fe = signal<Record<string, string>>({});
  done = signal(false);
  verify = signal(false);
  loaded = signal(false);

  constructor() {
    this.auth.loadSettings().subscribe(() => this.loaded.set(true));
  }

  policy() {
    const s = this.auth.settings();
    const parts = [`at least ${s['passwordMinLength'] ?? 8} characters`];
    if (s['passwordRequireUpper'] === 'true') parts.push('an upper-case letter');
    if (s['passwordRequireLower'] === 'true') parts.push('a lower-case letter');
    if (s['passwordRequireDigit'] === 'true') parts.push('a digit');
    if (s['passwordRequireSpecial'] === 'true') parts.push('a special character');
    return 'Password: ' + parts.join(', ') + '.';
  }

  submit() {
    const fe: Record<string, string> = {};
    if (!this.m.firstName.trim()) fe['firstName'] = 'First name is required.';
    if (!this.m.lastName.trim()) fe['lastName'] = 'Last name is required.';
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(this.m.email.trim())) fe['email'] = 'Enter a valid e-mail address.';
    if (this.m.password !== this.m.confirmPassword) fe['confirmPassword'] = 'The passwords do not match.';
    if (this.auth.flag('termsRequired') && !this.m.acceptTerms) fe['acceptTerms'] = 'You must accept the terms.';
    this.fe.set(fe);
    this.error.set('');
    if (Object.keys(fe).length) {
      this.error.set('Please correct the highlighted fields.');
      return;
    }
    this.busy.set(true);
    this.http.post<{ verificationRequired: boolean }>('/api/auth/register', { ...this.m, email: this.m.email.trim() }).subscribe({
      next: r => {
        this.busy.set(false);
        this.verify.set(!!r?.verificationRequired);
        this.done.set(true);
      },
      error: e => {
        this.busy.set(false);
        const s = serverErrors(e);
        this.error.set(s.message);
        this.fe.set(s.fields);
      },
    });
  }
}
