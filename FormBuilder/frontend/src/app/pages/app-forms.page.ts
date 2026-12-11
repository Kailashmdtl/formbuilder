import { DatePipe } from '@angular/common';
import { Component, effect, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Api, errorMessage } from '../api.service';
import { AutoFocus } from '../shared/auto-focus';
import { Application, FormSummary } from '../models';

@Component({
  selector: 'app-app-forms',
  imports: [FormsModule, DatePipe, RouterLink, AutoFocus],
  template: `
    <div class="page-head">
      <div>
        <div class="crumbs"><a routerLink="/apps">Applications</a> / {{ app()?.name }}</div>
        <h1>{{ app()?.name }}</h1>
        <p class="sub">{{ app()?.description || 'Design the forms of this application.' }}</p>
      </div>
      <div class="actions">
        @if (forms().length) { <a class="btn" [routerLink]="['/apps', appId(), 'generate']">⚙ Generate application</a> }
        <button class="btn primary" type="button" (click)="openCreate()">+ New form</button>
      </div>
    </div>

    @if (error()) { <div class="notice error" role="alert">{{ error() }}</div> }

    @if (loading()) {
      <p class="sub">Loading…</p>
    } @else if (!forms().length) {
      <div class="empty">
        <h2>No forms yet</h2>
        <p>Create your first form and drag fields onto the canvas.</p>
        <button class="btn primary" type="button" (click)="openCreate()">Create form</button>
      </div>
    } @else {
      <div class="card">
        <table class="table">
          <thead><tr><th>Form</th><th>Fields</th><th>Last updated</th><th></th></tr></thead>
          <tbody>
            @for (f of forms(); track f.id) {
              <tr>
                <td><a [routerLink]="['/apps', appId(), 'forms', f.id]"><b>{{ f.name }}</b></a></td>
                <td>{{ f.fieldCount }}</td>
                <td class="muted">{{ f.updatedAt | date: 'medium' }}</td>
                <td>
                  <div class="actions" style="justify-content:flex-end">
                    <a class="btn small" [routerLink]="['/apps', appId(), 'forms', f.id]">Edit</a>
                    <a class="btn small" [routerLink]="['/apps', appId(), 'forms', f.id, 'preview']">Preview</a>
                    <a class="btn small" [routerLink]="['/apps', appId(), 'forms', f.id, 'submissions']">Submissions</a>
                    <button class="btn danger small" type="button" (click)="remove(f)">Delete</button>
                  </div>
                </td>
              </tr>
            }
          </tbody>
        </table>
      </div>
    }

    @if (creating()) {
      <div class="backdrop" (click)="creating.set(false)">
        <form class="modal" role="dialog" aria-modal="true" aria-labelledby="nf" (click)="$event.stopPropagation()" (ngSubmit)="create()">
          <h2 id="nf">New form</h2>
          @if (modalError()) { <div class="notice error">{{ modalError() }}</div> }
          <div class="form-row">
            <label class="field-label" for="fname">Form name</label>
            <input id="fname" class="field" name="name" [(ngModel)]="name" appAutoFocus maxlength="160">
          </div>
          <div class="actions" style="justify-content:flex-end">
            <button class="btn" type="button" (click)="creating.set(false)">Cancel</button>
            <button class="btn primary" type="submit" [disabled]="busy()">Create and open builder</button>
          </div>
        </form>
      </div>
    }`,
})
export class AppFormsPage {
  private api = inject(Api);
  private router = inject(Router);
  appId = input.required<string>();
  app = signal<Application | null>(null);
  forms = signal<FormSummary[]>([]);
  loading = signal(true);
  error = signal('');
  creating = signal(false);
  busy = signal(false);
  modalError = signal('');
  name = '';

  constructor() {
    effect(() => {
      const id = this.appId();
      this.loading.set(true);
      this.api.application(id).subscribe({ next: a => this.app.set(a), error: e => this.error.set(errorMessage(e)) });
      this.api.forms(id).subscribe({
        next: f => { this.forms.set(f); this.loading.set(false); },
        error: e => { this.error.set(errorMessage(e)); this.loading.set(false); },
      });
    });
  }

  openCreate() { this.name = ''; this.modalError.set(''); this.creating.set(true); }

  create() {
    if (!this.name.trim()) { this.modalError.set('Form name is required.'); return; }
    this.busy.set(true);
    this.api.createForm(this.appId(), {
      name: this.name,
      attributes: { description: '', submitLabel: 'Submit' },
      fields: [],
    }).subscribe({
      next: f => { this.busy.set(false); this.creating.set(false); this.router.navigate(['/apps', this.appId(), 'forms', f.id]); },
      error: e => { this.busy.set(false); this.modalError.set(errorMessage(e)); },
    });
  }

  remove(f: FormSummary) {
    if (!confirm(`Delete form "${f.name}"? This cannot be undone.`)) return;
    this.api.deleteForm(f.id).subscribe({
      next: () => this.forms.update(l => l.filter(x => x.id !== f.id)),
      error: e => this.error.set(errorMessage(e)),
    });
  }
}
