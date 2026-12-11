import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { AdminRequest, AdminView, Api, AuditEntry, Dashboard, FormInfo, FormPermission } from '../core/api';
import { AuthService, serverErrors } from '../core/auth';
import { UI, personName } from '../core/ui';

/** System-wide figures: administrators, users, submissions per form, latest activity. */
@Component({
  selector: 'app-super-admin-dashboard',
  imports: [RouterLink, UI],
  template: ` <div class="page-head">
      <div>
        <h1>Super Admin dashboard</h1>
        <p class="sub">The whole application at a glance.</p>
      </div>
      <div class="actions"><a class="btn primary" routerLink="/super-admin/admins">Manage administrators</a></div>
    </div>
    @if (error()) {
      <div class="notice error" role="alert">{{ error() }}</div>
    }
    @if (d(); as d) {
      <div class="stats">
        <app-stat label="Administrators" [value]="d.totalAdmins ?? 0" />
        <app-stat label="Users" [value]="d.totalUsers ?? 0" />
        <app-stat label="Forms" [value]="d.totalForms ?? d.forms.length" />
        <app-stat label="Submissions" [value]="d.totals.total" />
        <app-stat label="Pending" [value]="d.totals.pending" tone="pending" />
        <app-stat label="Approved" [value]="d.totals.approved" tone="approved" />
        <app-stat label="Rejected" [value]="d.totals.rejected" tone="rejected" />
      </div>
      <div class="two-col">
        <div class="card">
          <h2>Submissions by form</h2>
          <app-form-chart [data]="d.forms" />
        </div>
        <div class="card">
          <div class="page-head" style="margin-bottom:8px">
            <h2 style="margin:0">Latest activity</h2>
            <a class="btn small" routerLink="/audit">Audit log</a>
          </div>
          <table class="table">
            <tbody>
              @for (l of d.recentActivity ?? []; track l.id) {
                <tr>
                  <td>
                    <b>{{ l.action }}</b>
                    <div class="sub" style="font-size:12px">{{ l.actor }}</div>
                  </td>
                  <td class="sub">{{ l.createdAt | date: 'short' }}</td>
                </tr>
              } @empty {
                <tr>
                  <td class="sub">No activity yet.</td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      </div>
    }`,
})
export class SuperAdminDashboardPage {
  private api = inject(Api);
  d = signal<Dashboard | null>(null);
  error = signal('');
  constructor() {
    this.api.dashboard('super-admin').subscribe({ next: d => this.d.set(d), error: e => this.error.set(serverErrors(e).message) });
  }
}

/** Create, edit, deactivate and delete administrators and their per-form permissions. */
@Component({
  selector: 'app-admins',
  imports: [FormsModule, UI],
  template: ` <div class="page-head">
      <div>
        <h1>Administrators</h1>
        <p class="sub">Administrators review the forms you allow them to.</p>
      </div>
      <button class="btn primary" type="button" (click)="openNew()">+ New administrator</button>
    </div>
    @if (error()) {
      <div class="notice error" role="alert">{{ error() }}</div>
    }
    @if (message()) {
      <div class="notice success" role="status">{{ message() }}</div>
    }
    <div class="card" style="overflow:auto">
      <table class="table">
        <thead>
          <tr>
            <th>Name</th>
            <th>E-mail</th>
            <th>Status</th>
            <th>Forms</th>
            <th>In scope</th>
            <th>Reviews</th>
            <th></th>
          </tr>
        </thead>
        <tbody>
          @for (a of admins(); track a.id) {
            <tr>
              <td>{{ name(a) }}</td>
              <td>{{ a.email }}</td>
              <td>
                @if (a.activated) {
                  <span class="badge approved">Active</span>
                } @else {
                  <span class="badge rejected">Inactive</span>
                }
              </td>
              <td>{{ formsOf(a) }}</td>
              <td>{{ a.submissionsInScope }}</td>
              <td>{{ a.reviewsDone }}</td>
              <td>
                <div class="actions" style="justify-content:flex-end">
                  <button class="btn small" type="button" (click)="openEdit(a)">Edit</button>
                  <button class="btn small" type="button" (click)="sendReset(a)">Send reset link</button>
                  <button class="btn small danger" type="button" (click)="toDelete.set(a)">Delete</button>
                </div>
              </td>
            </tr>
          } @empty {
            <tr>
              <td colspan="7" class="sub">No administrators yet.</td>
            </tr>
          }
        </tbody>
      </table>
    </div>

    @if (editing(); as e) {
      <app-dialog [title]="e.id ? 'Edit administrator' : 'New administrator'" (closed)="editing.set(null)">
        @if (formError()) {
          <div class="notice error" role="alert">{{ formError() }}</div>
        }
        <div class="fields">
          <div class="half">
            <label class="field-label" for="afn">First name</label><input id="afn" class="field" [(ngModel)]="e.req.firstName" />
            @if (fe()['firstName']) {
              <div class="err">{{ fe()['firstName'] }}</div>
            }
          </div>
          <div class="half">
            <label class="field-label" for="aln">Last name</label><input id="aln" class="field" [(ngModel)]="e.req.lastName" />
            @if (fe()['lastName']) {
              <div class="err">{{ fe()['lastName'] }}</div>
            }
          </div>
          @if (!e.id) {
            <div class="half">
              <label class="field-label" for="aem">E-mail</label><input id="aem" class="field" type="email" [(ngModel)]="e.req.email" />
              @if (fe()['email']) {
                <div class="err">{{ fe()['email'] }}</div>
              }
            </div>
            <div class="half">
              <label class="field-label" for="apw">Initial password</label
              ><input id="apw" class="field" type="password" [(ngModel)]="e.req.password" autocomplete="new-password" />
              <div class="help">Leave empty to e-mail a link to choose one.</div>
              @if (fe()['password']) {
                <div class="err">{{ fe()['password'] }}</div>
              }
            </div>
          }
          <div>
            <label class="inline"><input type="checkbox" [(ngModel)]="e.req.activated" /> Active (can sign in)</label>
            <label class="inline"><input type="checkbox" [(ngModel)]="e.req.canManageUsers" /> May manage user accounts</label>
          </div>
        </div>
        <h2 style="margin-top:16px">Form permissions</h2>
        @if (fe()['permissions']) {
          <div class="err">{{ fe()['permissions'] }}</div>
        }
        <table class="table perm-table">
          <thead>
            <tr>
              <th>Form</th>
              <th>View</th>
              <th>Edit</th>
              <th>Approve</th>
              <th>Delete</th>
              <th>Export</th>
            </tr>
          </thead>
          <tbody>
            @for (p of e.req.permissions; track p.formKey) {
              <tr>
                <td>{{ formName(p.formKey) }}</td>
                <td><input type="checkbox" [(ngModel)]="p.canView" [attr.aria-label]="'View ' + formName(p.formKey)" /></td>
                <td>
                  <input
                    type="checkbox"
                    [(ngModel)]="p.canEdit"
                    [disabled]="!p.canView"
                    [attr.aria-label]="'Edit ' + formName(p.formKey)"
                  />
                </td>
                <td>
                  <input
                    type="checkbox"
                    [(ngModel)]="p.canApprove"
                    [disabled]="!p.canView"
                    [attr.aria-label]="'Approve ' + formName(p.formKey)"
                  />
                </td>
                <td>
                  <input
                    type="checkbox"
                    [(ngModel)]="p.canDelete"
                    [disabled]="!p.canView"
                    [attr.aria-label]="'Delete ' + formName(p.formKey)"
                  />
                </td>
                <td>
                  <input
                    type="checkbox"
                    [(ngModel)]="p.canExport"
                    [disabled]="!p.canView"
                    [attr.aria-label]="'Export ' + formName(p.formKey)"
                  />
                </td>
              </tr>
            }
          </tbody>
        </table>
        <div class="actions" style="margin-top:14px">
          <button class="btn primary" type="button" [disabled]="busy()" (click)="save()">Save</button>
          <button class="btn" type="button" (click)="editing.set(null)">Cancel</button>
        </div>
      </app-dialog>
    }
    @if (toDelete(); as a) {
      <app-dialog title="Delete administrator" (closed)="toDelete.set(null)">
        <p>Delete {{ a.email }}? Their reviews stay in the history and the audit log.</p>
        <div class="actions">
          <button class="btn danger" type="button" (click)="remove(a)">Delete</button
          ><button class="btn" type="button" (click)="toDelete.set(null)">Cancel</button>
        </div>
      </app-dialog>
    }`,
})
export class AdminsPage {
  private api = inject(Api);
  admins = signal<AdminView[]>([]);
  forms = signal<FormInfo[]>([]);
  editing = signal<{ id: number | null; req: AdminRequest } | null>(null);
  toDelete = signal<AdminView | null>(null);
  error = signal('');
  formError = signal('');
  message = signal('');
  fe = signal<Record<string, string>>({});
  busy = signal(false);
  name = (a: AdminView) => personName(a);

  constructor() {
    this.load();
    this.api.forms().subscribe({ next: f => this.forms.set(f) });
  }

  load() {
    this.api.admins().subscribe({ next: a => this.admins.set(a), error: e => this.error.set(serverErrors(e).message) });
  }
  formName(key: string) {
    return this.forms().find(f => f.formKey === key)?.name ?? key;
  }
  formsOf(a: AdminView) {
    return (
      a.permissions
        .filter(p => p.canView)
        .map(p => this.formName(p.formKey))
        .join(', ') || '—'
    );
  }

  openNew() {
    this.reset();
    this.api
      .defaultPermissions()
      .subscribe(perms =>
        this.editing.set({
          id: null,
          req: { email: '', firstName: '', lastName: '', password: '', activated: true, canManageUsers: false, permissions: perms },
        }),
      );
  }

  openEdit(a: AdminView) {
    this.reset();
    this.api.defaultPermissions().subscribe(defaults => {
      const perms: FormPermission[] = defaults.map(d => ({
        ...(a.permissions.find(p => p.formKey === d.formKey) ?? {
          ...d,
          canView: false,
          canEdit: false,
          canApprove: false,
          canDelete: false,
          canExport: false,
        }),
      }));
      this.editing.set({
        id: a.id,
        req: {
          firstName: a.firstName ?? '',
          lastName: a.lastName ?? '',
          activated: a.activated,
          canManageUsers: a.canManageUsers,
          permissions: perms,
        },
      });
    });
  }

  save() {
    const e = this.editing()!;
    const req = {
      ...e.req,
      permissions: e.req.permissions.map(p =>
        p.canView ? p : { ...p, canEdit: false, canApprove: false, canDelete: false, canExport: false },
      ),
    };
    this.busy.set(true);
    (e.id ? this.api.updateAdmin(e.id, req) : this.api.createAdmin(req)).subscribe({
      next: a => {
        this.busy.set(false);
        this.editing.set(null);
        this.message.set(`Saved ${a.email}.`);
        this.load();
      },
      error: err => {
        this.busy.set(false);
        const s = serverErrors(err);
        this.formError.set(s.message);
        this.fe.set(s.fields);
      },
    });
  }

  sendReset(a: AdminView) {
    this.api
      .resetAdminPassword(a.id)
      .subscribe({
        next: () => this.message.set(`A password reset link was sent to ${a.email}.`),
        error: e => this.error.set(serverErrors(e).message),
      });
  }

  remove(a: AdminView) {
    this.api.deleteAdmin(a.id).subscribe({
      next: () => {
        this.toDelete.set(null);
        this.message.set(`Deleted ${a.email}.`);
        this.load();
      },
      error: e => {
        this.toDelete.set(null);
        this.error.set(serverErrors(e).message);
      },
    });
  }

  private reset() {
    this.formError.set('');
    this.fe.set({});
    this.message.set('');
    this.error.set('');
  }
}

/** Open or close forms for new submissions. */
@Component({
  selector: 'app-forms-admin',
  imports: [],
  template: ` <div class="page-head">
      <div>
        <h1>Forms</h1>
        <p class="sub">A disabled form accepts no new submissions; existing ones stay available.</p>
      </div>
    </div>
    @if (error()) {
      <div class="notice error" role="alert">{{ error() }}</div>
    }
    <div class="card">
      <table class="table">
        <thead>
          <tr>
            <th>Form</th>
            <th>Description</th>
            <th>Status</th>
            <th></th>
          </tr>
        </thead>
        <tbody>
          @for (f of forms(); track f.formKey) {
            <tr>
              <td>
                <b>{{ f.name }}</b>
              </td>
              <td class="sub">{{ f.description }}</td>
              <td>
                @if (f.enabled) {
                  <span class="badge approved">Enabled</span>
                } @else {
                  <span class="badge rejected">Disabled</span>
                }
              </td>
              <td>
                <button class="btn small" type="button" (click)="toggle(f)">{{ f.enabled ? 'Disable' : 'Enable' }}</button>
              </td>
            </tr>
          }
        </tbody>
      </table>
    </div>`,
})
export class FormsAdminPage {
  private api = inject(Api);
  forms = signal<FormInfo[]>([]);
  error = signal('');
  constructor() {
    this.api.forms().subscribe({ next: f => this.forms.set(f), error: e => this.error.set(serverErrors(e).message) });
  }
  toggle(f: FormInfo) {
    this.api.setFormEnabled(f.formKey, !f.enabled).subscribe({
      next: u => this.forms.update(list => list.map(x => (x.formKey === u.formKey ? u : x))),
      error: e => this.error.set(serverErrors(e).message),
    });
  }
}

/** Audit log: everything for the Super Admin, own actions for administrators (filtered by the server). */
@Component({
  selector: 'app-audit',
  imports: [FormsModule, UI],
  template: ` <div class="page-head">
      <div>
        <h1>{{ auth.isSuperAdmin() ? 'Audit log' : 'My activity' }}</h1>
        <p class="sub">Sign-ins, account changes, submissions and reviews.</p>
      </div>
    </div>
    @if (error()) {
      <div class="notice error" role="alert">{{ error() }}</div>
    }
    <div class="filters">
      @if (auth.isSuperAdmin()) {
        <input class="field" placeholder="Actor e-mail" [(ngModel)]="actor" (keyup.enter)="load(0)" aria-label="Actor" />
      }
      <input class="field" placeholder="Action, e.g. LOGIN" [(ngModel)]="action" (keyup.enter)="load(0)" aria-label="Action" />
      <button class="btn" type="button" (click)="load(0)">Filter</button>
    </div>
    <div class="card" style="overflow:auto">
      <table class="table">
        <thead>
          <tr>
            <th>When</th>
            <th>Actor</th>
            <th>Action</th>
            <th>Object</th>
            <th>Details</th>
          </tr>
        </thead>
        <tbody>
          @for (l of rows(); track l.id) {
            <tr>
              <td>{{ l.createdAt | date: 'medium' }}</td>
              <td>{{ l.actor }}</td>
              <td>
                <b>{{ l.action }}</b>
              </td>
              <td>{{ l.entityType }} {{ l.entityId }}</td>
              <td class="sub">{{ l.details }}</td>
            </tr>
          } @empty {
            <tr>
              <td colspan="5" class="sub">No entries.</td>
            </tr>
          }
        </tbody>
      </table>
      <app-pager [page]="page()" [total]="total()" [size]="50" (go)="load($event)" />
    </div>`,
})
export class AuditPage {
  auth = inject(AuthService);
  private api = inject(Api);
  rows = signal<AuditEntry[]>([]);
  total = signal(0);
  page = signal(0);
  error = signal('');
  actor = '';
  action = '';
  constructor() {
    this.load(0);
  }
  load(page: number) {
    this.page.set(page);
    this.api.auditLogs({ actor: this.actor, action: this.action.trim().toUpperCase(), page, size: 50 }).subscribe({
      next: r => {
        this.rows.set(r.rows);
        this.total.set(r.total);
      },
      error: e => this.error.set(serverErrors(e).message),
    });
  }
}

const LABELS: Record<string, string> = {
  appName: 'Application name',
  registrationEnabled: 'Public registration',
  mobileField: 'Mobile number at registration',
  termsRequired: 'Require accepting the terms',
  termsText: 'Terms text',
  emailVerification: 'Verify e-mail before first sign-in',
  forgotPassword: 'Forgot password',
  passwordMinLength: 'Minimum password length',
  passwordRequireUpper: 'Password needs an upper-case letter',
  passwordRequireLower: 'Password needs a lower-case letter',
  passwordRequireDigit: 'Password needs a digit',
  passwordRequireSpecial: 'Password needs a special character',
  defaultUserRole: 'Role of new accounts',
  adminDashboard: 'Administrator dashboard',
  superAdminDashboard: 'Super Admin dashboard',
  approvalWorkflow: 'Approval workflow (edits by users return to Pending)',
  userEdit: 'Users may edit their submissions',
  adminDefaultView: 'New administrators: view',
  adminDefaultEdit: 'New administrators: edit',
  adminDefaultApprove: 'New administrators: approve',
  adminDefaultDelete: 'New administrators: delete',
  adminDefaultExport: 'New administrators: export',
};
const CHOICES: Record<string, string[]> = {
  mobileField: ['hidden', 'optional', 'required'],
  userEdit: ['never', 'pending', 'always'],
  defaultUserRole: ['ROLE_USER'],
};

/** Authentication and workflow settings; defaults come from FormBuilder, changes are stored in the database. */
@Component({
  selector: 'app-settings',
  imports: [FormsModule],
  template: ` <div class="page-head">
      <div>
        <h1>Settings</h1>
        <p class="sub">Authentication and user management.</p>
      </div>
      <button class="btn primary" type="button" [disabled]="busy()" (click)="save()">Save settings</button>
    </div>
    @if (error()) {
      <div class="notice error" role="alert">{{ error() }}</div>
    }
    @if (saved()) {
      <div class="notice success" role="status">Settings saved.</div>
    }
    <div class="card">
      <div class="fields">
        @for (k of keys(); track k) {
          <div class="half">
            @if (isFlag(k)) {
              <label class="inline"
                ><input
                  type="checkbox"
                  [checked]="values[k] === 'true'"
                  (change)="values[k] = $any($event.target).checked ? 'true' : 'false'"
                />
                {{ label(k) }}</label
              >
            } @else if (choices[k]) {
              <label class="field-label" [for]="'s-' + k">{{ label(k) }}</label>
              <select class="field" [id]="'s-' + k" [(ngModel)]="values[k]">
                @for (c of choices[k]; track c) {
                  <option [value]="c">{{ c }}</option>
                }
              </select>
            } @else {
              <label class="field-label" [for]="'s-' + k">{{ label(k) }}</label>
              <input class="field" [id]="'s-' + k" [(ngModel)]="values[k]" />
            }
            @if (fe()[k]) {
              <div class="err">{{ fe()[k] }}</div>
            }
          </div>
        }
      </div>
    </div>`,
})
export class SettingsPage {
  private api = inject(Api);
  private auth = inject(AuthService);
  values: Record<string, string> = {};
  original: Record<string, string> = {};
  keys = signal<string[]>([]);
  choices = CHOICES;
  busy = signal(false);
  saved = signal(false);
  error = signal('');
  fe = signal<Record<string, string>>({});

  constructor() {
    this.api.settings().subscribe({
      next: s => {
        this.values = { ...s };
        this.original = s;
        this.keys.set(Object.keys(s));
      },
      error: e => this.error.set(serverErrors(e).message),
    });
  }

  label(k: string) {
    return LABELS[k] ?? k;
  }
  isFlag(k: string) {
    return this.original[k] === 'true' || this.original[k] === 'false';
  }

  save() {
    const changed: Record<string, string> = {};
    for (const k of this.keys()) if (this.values[k] !== this.original[k]) changed[k] = this.values[k];
    this.busy.set(true);
    this.saved.set(false);
    this.api.saveSettings(changed).subscribe({
      next: s => {
        this.busy.set(false);
        this.values = { ...s };
        this.original = s;
        this.saved.set(true);
        this.fe.set({});
        this.error.set('');
        this.auth.loadSettings().subscribe();
      },
      error: e => {
        this.busy.set(false);
        const x = serverErrors(e);
        this.error.set(x.message);
        this.fe.set(x.fields);
      },
    });
  }
}
