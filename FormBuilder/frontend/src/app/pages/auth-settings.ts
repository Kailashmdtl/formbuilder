import { Component, effect, inject, input, output, signal } from '@angular/core';
import { Api, errorMessage } from '../api.service';

interface Item { key: string; label: string; help?: string; }
interface Group { title: string; items: Item[]; }

/** Settings of the generated application's user registration, sign-in, roles and approval workflow. */
const GROUPS: Group[] = [
  { title: 'Registration', items: [
    { key: 'registrationEnabled', label: 'Users can register themselves', help: 'Off: only administrators create accounts.' },
    { key: 'mobileField', label: 'Mobile number at registration' },
    { key: 'emailVerification', label: 'Verify the e-mail address before the first sign-in' },
    { key: 'termsRequired', label: 'Users must accept the terms' },
    { key: 'termsText', label: 'Terms text' },
    { key: 'defaultUserRole', label: 'Role of new accounts' },
  ] },
  { title: 'Passwords', items: [
    { key: 'forgotPassword', label: '"Forgot password" with an e-mailed reset link', help: 'Links expire after 60 minutes and work once.' },
    { key: 'passwordMinLength', label: 'Minimum length' },
    { key: 'passwordRequireUpper', label: 'Upper-case letter required' },
    { key: 'passwordRequireLower', label: 'Lower-case letter required' },
    { key: 'passwordRequireDigit', label: 'Digit required' },
    { key: 'passwordRequireSpecial', label: 'Special character required' },
  ] },
  { title: 'Dashboards and workflow', items: [
    { key: 'adminDashboard', label: 'Administrator dashboard' },
    { key: 'superAdminDashboard', label: 'Super Admin dashboard' },
    { key: 'approvalWorkflow', label: 'Approval workflow', help: 'Submissions start as Pending; administrators approve or reject them. A user edit returns it to Pending.' },
    { key: 'userEdit', label: 'Users may edit their submissions', help: 'never, only while pending, or always.' },
  ] },
  { title: 'Default permissions of new administrators (per form)', items: [
    { key: 'adminDefaultView', label: 'View' },
    { key: 'adminDefaultEdit', label: 'Edit' },
    { key: 'adminDefaultApprove', label: 'Approve / reject' },
    { key: 'adminDefaultDelete', label: 'Delete' },
    { key: 'adminDefaultExport', label: 'Export' },
  ] },
];

@Component({
  selector: 'app-auth-settings',
  styles: [`
    :host { grid-column: 1 / -1; display: block; }
    .groups { display: grid; grid-template-columns: repeat(auto-fill, minmax(280px, 1fr)); gap: 18px; }
    .group h3 { font-size: 14px; margin: 0 0 8px; }
    .row { margin-bottom: 10px; }
    .mini { font-size: 12px; }
  `],
  template: `
    <section class="card">
      <h2>2. Authentication and user management</h2>
      <p class="sub">Every generated application has its own user registration and sign-in, three roles (User, Admin, Super Admin),
        per-form administrator permissions and a submission approval workflow. These are the defaults of the generated application;
        its Super Admin can change them later. The first Super Admin account is created at start-up from
        <code>APP_SUPER_ADMIN_EMAIL</code> / <code>APP_SUPER_ADMIN_PASSWORD</code> (no default password is built in).</p>
      @if (error()) { <div class="notice error" role="alert">{{ error() }}</div> }
      @if (errors().length) { <div class="notice error" role="alert"><ul style="margin:0;padding-left:18px">@for (e of errors(); track e) { <li>{{ e }}</li> }</ul></div> }
      @if (saved$()) { <div class="notice success" role="status">Settings saved. They apply to the next generated project.</div> }
      @if (values(); as v) {
        <div class="groups">
          @for (g of groups; track g.title) {
            <div class="group"><h3>{{ g.title }}</h3>
              @for (i of g.items; track i.key) {
                <div class="row">
                  @if (isFlag(i.key)) {
                    <label class="inline"><input type="checkbox" [checked]="v[i.key] === 'true'" (change)="set(i.key, $any($event.target).checked ? 'true' : 'false')"> {{ i.label }}</label>
                  } @else if (choices()[i.key]) {
                    <label class="field-label" [for]="'ac-' + i.key">{{ i.label }}</label>
                    <select class="field" [id]="'ac-' + i.key" [value]="v[i.key]" (change)="set(i.key, $any($event.target).value)">
                      @for (c of choices()[i.key]; track c) { <option [value]="c" [selected]="c === v[i.key]">{{ c }}</option> }
                    </select>
                  } @else {
                    <label class="field-label" [for]="'ac-' + i.key">{{ i.label }}</label>
                    <input class="field" [id]="'ac-' + i.key" [type]="i.key === 'passwordMinLength' ? 'number' : 'text'" [value]="v[i.key]" (input)="set(i.key, $any($event.target).value)">
                  }
                  @if (i.help) { <div class="sub mini">{{ i.help }}</div> }
                </div>
              }
            </div>
          }
        </div>
        <div class="actions" style="margin-top:8px">
          <button class="btn primary" type="button" [disabled]="busy() || !dirty()" (click)="save()">{{ busy() ? 'Saving…' : 'Save settings' }}</button>
          <button class="btn" type="button" (click)="resetDefaults()">Restore defaults</button>
        </div>
      } @else { <p class="sub">Loading…</p> }
    </section>`,
})
export class AuthSettings {
  private api = inject(Api);
  appId = input.required<string>();
  saved = output<void>();
  groups = GROUPS;
  values = signal<Record<string, string> | null>(null);
  defaults = signal<Record<string, string>>({});
  choices = signal<Record<string, string[]>>({});
  dirty = signal(false);
  busy = signal(false);
  error = signal('');
  errors = signal<string[]>([]);

  constructor() {
    effect(() => {
      const id = this.appId();
      this.api.authConfig(id).subscribe({
        next: r => { this.values.set({ ...r.values }); this.defaults.set(r.defaults); this.choices.set(r.choices); },
        error: e => this.error.set(errorMessage(e)),
      });
    });
  }

  saved$ = signal(false);

  isFlag(key: string) { const d = this.defaults()[key]; return d === 'true' || d === 'false'; }

  set(key: string, value: string) {
    this.values.update(v => ({ ...v!, [key]: value }));
    this.dirty.set(true);
    this.saved$.set(false);
  }

  resetDefaults() {
    this.values.set({ ...this.defaults() });
    this.dirty.set(true);
  }

  save() {
    this.busy.set(true);
    this.error.set('');
    this.errors.set([]);
    this.api.saveAuthConfig(this.appId(), this.values()!).subscribe({
      next: r => { this.busy.set(false); this.values.set({ ...r.values }); this.dirty.set(false); this.saved$.set(true); this.saved.emit(); },
      error: e => { this.busy.set(false); const list = (e?.error?.errors ?? []) as string[]; if (list.length) this.errors.set(list); else this.error.set(errorMessage(e)); },
    });
  }
}
