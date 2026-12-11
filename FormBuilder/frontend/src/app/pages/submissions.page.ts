import { DatePipe } from '@angular/common';
import { Component, computed, effect, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Api, Submission, errorMessage } from '../api.service';
import { FormDef, isInput, normalizeField } from '../models';

/** Submissions received through a published (embedded) form. */
@Component({
  selector: 'app-submissions',
  imports: [RouterLink, DatePipe],
  template: `
    <div class="page-head">
      <div>
        <div class="crumbs"><a routerLink="/apps">Applications</a> / <a [routerLink]="['/apps', appId()]">{{ form()?.applicationName }}</a> / Submissions</div>
        <h1>{{ form()?.name }} — submissions</h1>
        <p class="sub">{{ total() }} submission(s) received through the published form.</p>
      </div>
      <div class="actions">
        <button class="btn" type="button" (click)="exportCsv()" [disabled]="!items().length">Export CSV (this page)</button>
        <a class="btn" [routerLink]="['/apps', appId(), 'forms', formId()]">Open builder</a>
      </div>
    </div>
    @if (error()) { <div class="notice error" role="alert">{{ error() }}</div> }
    @if (loading()) { <p class="sub">Loading…</p> }
    @else if (!items().length) { <div class="empty"><h2>No submissions yet</h2><p>Publish the form and share its link or embed code.</p></div> }
    @else {
      <div class="card" style="overflow:auto">
        <table class="table">
          <thead><tr><th>#</th><th>Received</th>@for (c of columns(); track c.name) { <th>{{ c.label }}</th> }</tr></thead>
          <tbody>
            @for (s of items(); track s.id) {
              <tr><td>{{ s.id }}</td><td class="muted">{{ s.submittedAt | date: 'medium' }}</td>
                @for (c of columns(); track c.name) { <td>{{ cell(s, c.name) }}</td> }</tr>
            }
          </tbody>
        </table>
        <div class="actions" style="justify-content:flex-end;margin-top:10px">
          <button class="btn small" type="button" [disabled]="page() === 0" (click)="load(page() - 1)">Previous</button>
          <span class="sub mini">Page {{ page() + 1 }} of {{ pages() }}</span>
          <button class="btn small" type="button" [disabled]="page() + 1 >= pages()" (click)="load(page() + 1)">Next</button>
        </div>
      </div>
    }`,
})
export class SubmissionsPage {
  private api = inject(Api);
  appId = input.required<string>();
  formId = input.required<string>();
  form = signal<FormDef | null>(null);
  items = signal<Submission[]>([]);
  total = signal(0);
  page = signal(0);
  loading = signal(true);
  error = signal('');
  readonly size = 20;
  columns = computed(() => (this.form()?.fields ?? []).map(normalizeField).filter(f => isInput(f.type)).map(f => ({ name: f.name, label: f.label })));
  pages = computed(() => Math.max(1, Math.ceil(this.total() / this.size)));

  constructor() {
    effect(() => {
      const id = this.formId();
      this.api.form(id).subscribe({ next: f => this.form.set(f), error: e => this.error.set(errorMessage(e)) });
      this.load(0);
    });
  }

  load(page: number) {
    this.loading.set(true);
    this.api.submissions(this.formId(), page, this.size).subscribe({
      next: p => { this.items.set(p.items); this.total.set(p.total); this.page.set(p.page); this.loading.set(false); },
      error: e => { this.error.set(errorMessage(e)); this.loading.set(false); },
    });
  }

  cell(s: Submission, name: string) {
    const v = s.data?.[name];
    return v === null || v === undefined ? '' : typeof v === 'boolean' ? (v ? 'Yes' : 'No') : String(v);
  }

  exportCsv() {
    const cols = this.columns();
    const esc = (raw: string) => {
      const x = /^[=+\-@\t\r]/.test(raw) ? "'" + raw : raw; // keep spreadsheet formulas inert
      return /[",\n]/.test(x) ? '"' + x.replace(/"/g, '""') + '"' : x;
    };
    const rows = [['id', 'submittedAt', ...cols.map(c => c.name)].join(',')];
    for (const s of this.items()) rows.push([String(s.id), s.submittedAt, ...cols.map(c => this.cell(s, c.name))].map(esc).join(','));
    const url = URL.createObjectURL(new Blob([rows.join('\n')], { type: 'text/csv' }));
    const a = document.createElement('a');
    a.href = url;
    a.download = (this.form()?.name ?? 'submissions') + '.csv';
    a.click();
    setTimeout(() => URL.revokeObjectURL(url), 10000);
  }
}
