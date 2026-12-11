import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { Api, FormInfo, SubmissionSummary, download } from '../core/api';
import { AuthService, serverErrors } from '../core/auth';
import { UI, personName } from '../core/ui';

/** Users: their own submissions. Administrators: the submissions of the forms they may view. Filters, search, paging, export. */
@Component({
  selector: 'app-submissions',
  imports: [FormsModule, RouterLink, UI],
  template: ` <div class="page-head">
      <div>
        <h1>{{ auth.isAdmin() ? 'Submissions' : 'My submissions' }}</h1>
        <p class="sub">{{ total() }} submission(s)</p>
      </div>
      <div class="actions">
        @if (auth.isAdmin() && formKey) {
          <button class="btn" type="button" (click)="exportCsv()">Export CSV</button>
        }
        @if (!auth.isAdmin() && formKey) {
          <a class="btn primary" [routerLink]="'/forms/' + formKey">+ New</a>
        }
      </div>
    </div>
    @if (error()) {
      <div class="notice error" role="alert">{{ error() }}</div>
    }
    <div class="filters">
      <select class="field" [(ngModel)]="formKey" (ngModelChange)="search(0)" aria-label="Form">
        <option value="">All forms</option>
        @for (f of forms(); track f.formKey) {
          <option [value]="f.formKey">{{ f.name }}</option>
        }
      </select>
      <select class="field" [(ngModel)]="status" (ngModelChange)="search(0)" aria-label="Status">
        <option value="">Any status</option>
        <option value="PENDING">Pending</option>
        <option value="APPROVED">Approved</option>
        <option value="REJECTED">Rejected</option>
      </select>
      @if (auth.isAdmin()) {
        <input
          class="field"
          type="search"
          placeholder="Search user, e-mail or #id"
          [(ngModel)]="q"
          (keyup.enter)="search(0)"
          aria-label="Search"
        />
        <button class="btn" type="button" (click)="search(0)">Search</button>
      }
    </div>
    <div class="card" style="overflow:auto">
      <table class="table">
        <thead>
          <tr>
            <th>#</th>
            <th>Form</th>
            @if (auth.isAdmin()) {
              <th>User</th>
            }
            <th>Summary</th>
            <th>Status</th>
            <th>Submitted</th>
            <th></th>
          </tr>
        </thead>
        <tbody>
          @for (s of rows(); track s.id) {
            <tr>
              <td>{{ s.id }}</td>
              <td>{{ s.formName }}</td>
              @if (auth.isAdmin()) {
                <td>
                  {{ name(s.owner) }}
                  <div class="sub" style="font-size:12px">{{ s.owner.email }}</div>
                </td>
              }
              <td>
                @for (p of preview(s); track p[0]) {
                  <div>
                    <span class="sub">{{ p[0] }}:</span> {{ p[1] }}
                  </div>
                }
              </td>
              <td><app-status [status]="s.status" /></td>
              <td>{{ s.createdAt | date: 'medium' }}</td>
              <td>
                <a class="btn small" [routerLink]="['/submissions', s.id]">{{ auth.isAdmin() ? 'Review' : 'Open' }}</a>
              </td>
            </tr>
          } @empty {
            <tr>
              <td colspan="7" class="sub">{{ loading() ? 'Loading…' : 'No submissions match.' }}</td>
            </tr>
          }
        </tbody>
      </table>
      <app-pager [page]="page()" [total]="total()" [size]="size" (go)="search($event)" />
    </div>`,
})
export class SubmissionsPage {
  auth = inject(AuthService);
  private api = inject(Api);
  private router = inject(Router);
  readonly size = 20;
  forms = signal<FormInfo[]>([]);
  rows = signal<SubmissionSummary[]>([]);
  total = signal(0);
  page = signal(0);
  loading = signal(true);
  error = signal('');
  formKey = '';
  status = '';
  q = '';
  name = personName;

  constructor() {
    const qp = inject(ActivatedRoute).snapshot.queryParamMap;
    this.formKey = qp.get('form') ?? '';
    this.status = qp.get('status') ?? '';
    this.api.forms().subscribe({ next: f => this.forms.set(f) });
    this.search(0);
  }

  preview(s: SubmissionSummary) {
    return Object.entries(s.preview ?? {}).filter(([, v]) => v !== '' && v != null);
  }

  search(page: number) {
    this.loading.set(true);
    this.page.set(page);
    this.router.navigate([], { queryParams: { form: this.formKey || null, status: this.status || null }, replaceUrl: true });
    this.api.submissions({ formKey: this.formKey, status: this.status, q: this.q, page, size: this.size }).subscribe({
      next: r => {
        this.rows.set(r.rows);
        this.total.set(r.total);
        this.loading.set(false);
        this.error.set('');
      },
      error: e => {
        this.rows.set([]);
        this.total.set(0);
        this.loading.set(false);
        this.error.set(serverErrors(e).message);
      },
    });
  }

  exportCsv() {
    this.api
      .exportCsv(this.formKey)
      .subscribe({ next: b => download(b, `${this.formKey}-submissions.csv`), error: e => this.error.set(serverErrors(e).message) });
  }
}
