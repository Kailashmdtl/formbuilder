import { DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { Api, errorMessage } from '../api.service';
import { AutoFocus } from '../shared/auto-focus';
import { Application } from '../models';

@Component({
  selector: 'app-applications',
  imports: [FormsModule, DatePipe, AutoFocus],
  template: `
    <div class="page-head">
      <div>
        <h1>Applications</h1>
        <p class="sub">Create an application, then design its forms.</p>
      </div>
      <button class="btn primary" type="button" (click)="openCreate()">+ Create application</button>
    </div>

    @if (error()) { <div class="notice error" role="alert">{{ error() }}</div> }

    @if (loading()) {
      <p class="sub">Loading…</p>
    } @else if (!apps().length) {
      <div class="empty">
        <h2>Your canvas is ready</h2>
        <p>Create an application to start designing forms.</p>
        <button class="btn primary" type="button" (click)="openCreate()">Create application</button>
      </div>
    } @else {
      <div class="grid3">
        @for (a of apps(); track a.id) {
          <article class="card">
            <div class="row-between">
              <h2 style="margin:0">{{ a.name }}</h2>
              <span class="tag">{{ a.formCount }} {{ a.formCount === 1 ? 'form' : 'forms' }}</span>
            </div>
            <p class="sub mini" style="margin:8px 0 14px;min-height:32px">{{ a.description || 'No description.' }}</p>
            <p class="muted mini">Created {{ a.createdAt | date: 'mediumDate' }}</p>
            <div class="actions">
              <button class="btn primary small" type="button" (click)="open(a)">Open</button>
              <button class="btn danger small" type="button" (click)="remove(a)">Delete</button>
            </div>
          </article>
        }
      </div>
    }

    @if (creating()) {
      <div class="backdrop" (click)="creating.set(false)">
        <form class="modal" role="dialog" aria-modal="true" aria-labelledby="ct" (click)="$event.stopPropagation()" (ngSubmit)="create()">
          <h2 id="ct">Create application</h2>
          @if (modalError()) { <div class="notice error">{{ modalError() }}</div> }
          <div class="form-row">
            <label class="field-label" for="an">Application name</label>
            <input id="an" class="field" name="name" [(ngModel)]="name" appAutoFocus required maxlength="120">
          </div>
          <div class="form-row">
            <label class="field-label" for="ad">Description (optional)</label>
            <textarea id="ad" class="field" name="description" rows="3" [(ngModel)]="description" maxlength="1000"></textarea>
          </div>
          <div class="actions" style="justify-content:flex-end">
            <button class="btn" type="button" (click)="creating.set(false)">Cancel</button>
            <button class="btn primary" type="submit" [disabled]="busy()">Create</button>
          </div>
        </form>
      </div>
    }`,
})
export class ApplicationsPage {
  private api = inject(Api);
  private router = inject(Router);
  apps = signal<Application[]>([]);
  loading = signal(true);
  error = signal('');
  creating = signal(false);
  busy = signal(false);
  modalError = signal('');
  name = '';
  description = '';

  constructor() { this.load(); }

  load() {
    this.api.applications().subscribe({
      next: a => { this.apps.set(a); this.loading.set(false); },
      error: e => { this.error.set(errorMessage(e)); this.loading.set(false); },
    });
  }

  openCreate() { this.name = ''; this.description = ''; this.modalError.set(''); this.creating.set(true); }

  create() {
    if (!this.name.trim()) { this.modalError.set('Application name is required.'); return; }
    this.busy.set(true);
    this.api.createApplication({ name: this.name, description: this.description }).subscribe({
      next: a => { this.busy.set(false); this.creating.set(false); this.open(a); },
      error: e => { this.busy.set(false); this.modalError.set(errorMessage(e)); },
    });
  }

  open(a: Application) { this.router.navigate(['/apps', a.id]); }

  remove(a: Application) {
    if (!confirm(`Delete "${a.name}" and all of its forms? This cannot be undone.`)) return;
    this.api.deleteApplication(a.id).subscribe({
      next: () => this.apps.update(l => l.filter(x => x.id !== a.id)),
      error: e => this.error.set(errorMessage(e)),
    });
  }
}
