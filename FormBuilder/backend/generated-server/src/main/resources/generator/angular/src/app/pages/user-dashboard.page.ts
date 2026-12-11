import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Api, Dashboard, FormInfo } from '../core/api';
import { AuthService, serverErrors } from '../core/auth';
import { UI } from '../core/ui';

/** The user's own figures (computed by the server from the user's submissions only). */
@Component({
  selector: 'app-user-dashboard',
  imports: [RouterLink, UI],
  template: ` <div class="page-head">
      <div>
        <h1>Welcome, {{ auth.me()?.firstName }}</h1>
        <p class="sub">Fill in a form or follow the status of your submissions.</p>
      </div>
    </div>
    @if (error()) {
      <div class="notice error" role="alert">{{ error() }}</div>
    }
    @if (d(); as d) {
      <div class="stats">
        <app-stat label="My submissions" [value]="d.totals.total" />
        <app-stat label="Pending" [value]="d.totals.pending" tone="pending" />
        <app-stat label="Approved" [value]="d.totals.approved" tone="approved" />
        <app-stat label="Rejected" [value]="d.totals.rejected" tone="rejected" />
      </div>
      <div class="two-col">
        <div class="card">
          <h2>Forms</h2>
          @for (f of forms(); track f.formKey) {
            <div class="actions" style="justify-content:space-between;border-bottom:1px solid var(--line);padding:8px 0">
              <div>
                <b>{{ f.name }}</b>
                @if (f.description) {
                  <div class="sub">{{ f.description }}</div>
                }
              </div>
              <a class="btn small primary" [routerLink]="'/forms/' + f.formKey">Fill in</a>
            </div>
          } @empty {
            <p class="sub">No forms are open at the moment.</p>
          }
        </div>
        <div class="card">
          <h2>My submissions by form</h2>
          <app-form-chart [data]="d.forms" />
        </div>
      </div>
      <div class="card">
        <div class="page-head" style="margin-bottom:8px">
          <h2 style="margin:0">Recent submissions</h2>
          <a class="btn small" routerLink="/submissions">View all</a>
        </div>
        <table class="table">
          <thead>
            <tr>
              <th>#</th>
              <th>Form</th>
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
                <td><app-status [status]="s.status" /></td>
                <td>{{ s.createdAt | date: 'medium' }}</td>
                <td><a class="btn small" [routerLink]="['/submissions', s.id]">Open</a></td>
              </tr>
            } @empty {
              <tr>
                <td colspan="5" class="sub">You have not submitted anything yet.</td>
              </tr>
            }
          </tbody>
        </table>
      </div>
    }`,
})
export class UserDashboardPage {
  auth = inject(AuthService);
  private api = inject(Api);
  d = signal<Dashboard | null>(null);
  forms = signal<FormInfo[]>([]);
  error = signal('');

  constructor() {
    this.api.dashboard('user').subscribe({ next: d => this.d.set(d), error: e => this.error.set(serverErrors(e).message) });
    this.api.forms().subscribe({ next: f => this.forms.set(f.filter(x => x.enabled)) });
  }
}
