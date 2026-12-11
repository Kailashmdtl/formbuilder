import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService, errorMessage } from '../api.service';

const SIDE = `
  <div class="auth-side">
    <div class="brandmark">M</div>
    <h1>MDTL AppForge</h1>
    <p>Design application forms with a visual drag and drop builder, save them as JSON, and preview them exactly the way your users will see them.</p>
  </div>`;

@Component({
  selector: 'app-login',
  imports: [ReactiveFormsModule, RouterLink],
  template: `
    <div class="auth-wrap">
      ${SIDE}
      <div class="auth-main">
        <form class="auth-card" [formGroup]="form" (ngSubmit)="submit()" novalidate>
          <h2>Welcome back</h2>
          <p class="sub">Sign in to build your forms.</p>
          @if (error()) { <div class="notice error" role="alert">{{ error() }}</div> }
          <div class="form-row">
            <label class="field-label" for="email">Email</label>
            <input id="email" class="field" type="email" formControlName="email" autocomplete="username"
                   [class.invalid]="bad('email')">
            @if (bad('email')) { <div class="err">Enter your email address.</div> }
          </div>
          <div class="form-row">
            <label class="field-label" for="password">Password</label>
            <input id="password" class="field" type="password" formControlName="password" autocomplete="current-password"
                   [class.invalid]="bad('password')">
            @if (bad('password')) { <div class="err">Enter your password.</div> }
          </div>
          <button class="btn primary" type="submit" [disabled]="busy()">{{ busy() ? 'Signing in…' : 'Sign in' }}</button>
          <p class="sub" style="margin-top:16px">New here? <a routerLink="/signup">Create an account</a></p>
        </form>
      </div>
    </div>`,
})
export class LoginPage {
  private fb = inject(FormBuilder);
  private auth = inject(AuthService);
  private router = inject(Router);
  error = signal('');
  busy = signal(false);
  form = this.fb.nonNullable.group({
    email: ['', [Validators.required, Validators.email]],
    password: ['', Validators.required],
  });

  bad(n: 'email' | 'password') { const c = this.form.controls[n]; return c.invalid && (c.touched || c.dirty); }

  submit() {
    this.error.set('');
    if (this.form.invalid) { this.form.markAllAsTouched(); return; }
    this.busy.set(true);
    this.auth.login(this.form.getRawValue()).subscribe({
      next: () => this.router.navigateByUrl('/apps'),
      error: e => { this.busy.set(false); this.error.set(errorMessage(e, 'Could not sign in.')); },
    });
  }
}

@Component({
  selector: 'app-signup',
  imports: [ReactiveFormsModule, RouterLink],
  template: `
    <div class="auth-wrap">
      ${SIDE}
      <div class="auth-main">
        <form class="auth-card" [formGroup]="form" (ngSubmit)="submit()" novalidate>
          <h2>Create your account</h2>
          <p class="sub">It only takes a minute.</p>
          @if (error()) { <div class="notice error" role="alert">{{ error() }}</div> }
          <div class="two">
            <div class="form-row">
              <label class="field-label" for="fn">First name</label>
              <input id="fn" class="field" formControlName="firstName" [class.invalid]="bad('firstName')">
              @if (bad('firstName')) { <div class="err">Required.</div> }
            </div>
            <div class="form-row">
              <label class="field-label" for="ln">Last name</label>
              <input id="ln" class="field" formControlName="lastName" [class.invalid]="bad('lastName')">
              @if (bad('lastName')) { <div class="err">Required.</div> }
            </div>
          </div>
          <div class="form-row">
            <label class="field-label" for="em">Email</label>
            <input id="em" class="field" type="email" formControlName="email" autocomplete="username" [class.invalid]="bad('email')">
            @if (bad('email')) { <div class="err">Enter a valid email address.</div> }
          </div>
          <div class="form-row">
            <label class="field-label" for="pw">Password</label>
            <input id="pw" class="field" type="password" formControlName="password" autocomplete="new-password" [class.invalid]="bad('password')">
            @if (bad('password')) { <div class="err">Use at least 8 characters.</div> }
          </div>
          <div class="form-row">
            <label class="field-label" for="pw2">Confirm password</label>
            <input id="pw2" class="field" type="password" formControlName="confirm" autocomplete="new-password" [class.invalid]="mismatch()">
            @if (mismatch()) { <div class="err">Passwords do not match.</div> }
          </div>
          <button class="btn primary" type="submit" [disabled]="busy()">{{ busy() ? 'Creating account…' : 'Sign up' }}</button>
          <p class="sub" style="margin-top:16px">Already registered? <a routerLink="/login">Sign in</a></p>
        </form>
      </div>
    </div>`,
})
export class SignupPage {
  private fb = inject(FormBuilder);
  private auth = inject(AuthService);
  private router = inject(Router);
  error = signal('');
  busy = signal(false);
  form = this.fb.nonNullable.group({
    firstName: ['', Validators.required],
    lastName: ['', Validators.required],
    email: ['', [Validators.required, Validators.email]],
    password: ['', [Validators.required, Validators.minLength(8)]],
    confirm: ['', Validators.required],
  });

  bad(n: 'firstName' | 'lastName' | 'email' | 'password') { const c = this.form.controls[n]; return c.invalid && (c.touched || c.dirty); }
  mismatch() {
    const f = this.form.controls;
    return (f.confirm.touched || f.confirm.dirty) && f.confirm.value !== f.password.value;
  }

  submit() {
    this.error.set('');
    if (this.form.invalid || this.form.controls.confirm.value !== this.form.controls.password.value) {
      this.form.markAllAsTouched();
      return;
    }
    this.busy.set(true);
    const { confirm, ...body } = this.form.getRawValue();
    this.auth.signup(body).subscribe({
      next: () => this.router.navigateByUrl('/apps'),
      error: e => { this.busy.set(false); this.error.set(errorMessage(e, 'Could not create the account.')); },
    });
  }
}
