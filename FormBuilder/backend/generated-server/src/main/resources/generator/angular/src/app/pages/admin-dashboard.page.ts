import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Api, Dashboard, download } from '../core/api';
import { AuthService, serverErrors } from '../core/auth';
import { UI, personName } from '../core/ui';

/** Statistics of the forms this administrator may view; the server limits the figures to those forms. */
@Component({
  selector: 'app-admin-dashboard',
  imports: [RouterLink, UI],
  template: ` <div class="page-head">
      <div>
        <h1>Review dashboard</h1>
        <p class="sub">Submissions of the forms you are allowed to review.</p>
      </div>
      <a class="btn primary" routerLink="/submissions" [queryParams]="{ status: 'PENDING' }">Review pending</a>
    </div>
    @if (error()) {
      <div class="notice error" role="alert">{{ error() }}</div>
    }
    @if (d(); as d) {
      <div class="stats">
        <app-stat label="Forms" [value]="d.totalForms ?? d.forms.length" />
        <app-stat label="Submitting users" [value]="d.totalUsers ?? 0" />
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
          <h2>Forms</h2>
          <table class="table">
            <thead>
              <tr>
                <th>Form</th>
                <th>Total</th>
                <th>Pending</th>
                <th></th>
              </tr>
            </thead>
            <tbody>
              @for (f of d.forms; track f.formKey) {
                <tr>
                  <td>
                    {{ f.name }}
                    @if (!f.enabled) {
                      <span class="badge">disabled</span>
                    }
                  </td>
                  <td>{{ f.total }}</td>
                  <td>{{ f.pending }}</td>
                  <td>
                    <div class="actions" style="justify-content:flex-end">
                      <a class="btn small" routerLink="/submissions" [queryParams]="{ form: f.formKey }">Open</a>
                      @if (canExport(f.formKey)) {
                        <button class="btn small" type="button" (click)="exportCsv(f.formKey)">Export CSV</button>
                      }
                    </div>
                  </td>
                </tr>
              } @empty {
                <tr>
                  <td colspan="4" class="sub">You have no form permissions yet. Ask the Super Admin.</td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      </div>
      <div class="card">
        <h2>Latest submissions</h2>
        <table class="table">
          <thead>
            <tr>
              <th>#</th>
              <th>Form</th>
              <th>User</th>
              <th>Status</th>
              <th>Submitted</th>
              <th></th>
            </tr>
          </thead>
          <tbody>
            @for (s of d.recent; track s.id) {
              <tr>
                <td>{{ s.id }}</td>
                <td>{{ s.formName }}</td>
                <td>{{ name(s.owner) }}</td>
                <td><app-status [status]="s.status" /></td>
                <td>{{ s.createdAt | date: 'medium' }}</td>
                <td><a class="btn small" [routerLink]="['/submissions', s.id]">Review</a></td>
              </tr>
            } @empty {
              <tr>
                <td colspan="6" class="sub">No submissions yet.</td>
              </tr>
            }
          </tbody>
        </table>
      </div>
    }`,
})
export class AdminDashboardPage {
  auth = inject(AuthService);
  private api = inject(Api);
  d = signal<Dashboard | null>(null);
  error = signal('');
  name = personName;

  constructor() {
    this.api.dashboard('admin').subscribe({ next: d => this.d.set(d), error: e => this.error.set(serverErrors(e).message) });
  }

  canExport(key: string) {
    const p = this.d()?.permissions;
    return p == null || p.some(x => x.formKey === key && x.canExport);
  }

  exportCsv(key: string) {
    this.api
      .exportCsv(key)
      .subscribe({ next: b => download(b, `${key}-submissions.csv`), error: e => this.error.set(serverErrors(e).message) });
  }
}
