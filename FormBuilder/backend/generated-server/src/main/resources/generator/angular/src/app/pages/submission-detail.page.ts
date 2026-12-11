import { Component, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Api, SubmissionView } from '../core/api';
import { AuthService, serverErrors } from '../core/auth';
import { UI, personName } from '../core/ui';

/** A submission with its data, status, review and history. Actions shown follow the permissions the server returns. */
@Component({
  selector: 'app-submission-detail',
  imports: [FormsModule, RouterLink, UI],
  template: ` @if (saved) {
      <div class="notice success" role="status">Thank you, your submission has been received.</div>
    }
    @if (error()) {
      <div class="notice error" role="alert">{{ error() }}</div>
    }
    @if (s(); as s) {
      <div class="page-head">
        <div>
          <h1>{{ s.formName }} #{{ s.id }}</h1>
          <p class="sub">
            <app-status [status]="s.status" /> · submitted {{ s.createdAt | date: 'medium' }}
            @if (auth.isAdmin()) {
              by {{ name(s.owner) }} ({{ s.owner.email }})
            }
          </p>
        </div>
        <div class="actions">
          <a class="btn" routerLink="/submissions">Back</a>
          @if (s.permissions.canEdit) {
            <a class="btn" [routerLink]="['/forms', s.formKey, s.id, 'edit']">Edit</a>
          }
          @if (s.permissions.canDelete) {
            <button class="btn danger" type="button" (click)="confirmDelete.set(true)">Delete</button>
          }
        </div>
      </div>
      @if (s.status !== 'PENDING' || s.reviewComment) {
        <div class="notice" [class.success]="s.status === 'APPROVED'" [class.error]="s.status === 'REJECTED'">
          <b>{{ s.status === 'APPROVED' ? 'Approved' : s.status === 'REJECTED' ? 'Rejected' : 'Pending' }}</b>
          @if (s.reviewedAt) {
            on {{ s.reviewedAt | date: 'medium' }}
          }
          @if (s.reviewedBy) {
            by {{ s.reviewedBy }}
          }
          @if (s.reviewComment) {
            <div style="margin-top:4px">“{{ s.reviewComment }}”</div>
          }
        </div>
      }
      <div class="two-col">
        <div class="card">
          <h2>Answers</h2>
          <dl class="kv">
            @for (f of s.fields; track f.name) {
              <dt>{{ f.label }}</dt>
              <dd>{{ show(s.data[f.name], f.type) }}</dd>
            }
          </dl>
        </div>
        <div>
          @if (s.permissions.canApprove) {
            <div class="card" style="margin-bottom:16px">
              <h2>Review</h2>
              <label class="field-label" for="c">Comment for the user</label>
              <textarea id="c" class="field" rows="3" [(ngModel)]="comment" maxlength="1000"></textarea>
              <div class="actions" style="margin-top:10px">
                <button class="btn primary" type="button" [disabled]="busy()" (click)="review('APPROVED')">Approve</button>
                <button class="btn danger" type="button" [disabled]="busy()" (click)="review('REJECTED')">Reject</button>
                @if (s.status !== 'PENDING') {
                  <button class="btn" type="button" [disabled]="busy()" (click)="review('PENDING')">Reopen</button>
                }
              </div>
            </div>
          }
          <div class="card">
            <h2>History</h2>
            <ul class="timeline">
              @for (h of s.history; track $index) {
                <li>
                  <b>{{ action(h.action) }}</b>
                  @if (h.status) {
                    <app-status [status]="h.status" />
                  }
                  <div class="sub">{{ h.actor }} · {{ h.at | date: 'medium' }}</div>
                  @if (h.comment) {
                    <div>“{{ h.comment }}”</div>
                  }
                </li>
              }
            </ul>
          </div>
        </div>
      </div>
      @if (confirmDelete()) {
        <app-dialog title="Delete submission" (closed)="confirmDelete.set(false)">
          <p>Delete {{ s.formName }} #{{ s.id }}? This cannot be undone.</p>
          <div class="actions">
            <button class="btn danger" type="button" (click)="remove()">Delete</button
            ><button class="btn" type="button" (click)="confirmDelete.set(false)">Cancel</button>
          </div>
        </app-dialog>
      }
    } @else if (!error()) {
      <p class="sub">Loading…</p>
    }`,
})
export class SubmissionDetailPage {
  auth = inject(AuthService);
  private api = inject(Api);
  private router = inject(Router);
  id = input.required<string>();
  s = signal<SubmissionView | null>(null);
  error = signal('');
  busy = signal(false);
  confirmDelete = signal(false);
  comment = '';
  saved = !!(history.state as { saved?: boolean } | null)?.saved;
  name = personName;

  ngOnInit() {
    this.api.submission(this.id()).subscribe({
      next: s => {
        this.s.set(s);
        this.comment = s.reviewComment ?? '';
      },
      error: e => this.error.set(serverErrors(e).message),
    });
  }

  show(v: unknown, type: string): string {
    if (v === null || v === undefined || v === '') return '—';
    if (typeof v === 'boolean') return v ? 'Yes' : 'No';
    if (typeof v === 'object') {
      const o = v as { label?: unknown; id?: unknown };
      return String(o.label ?? '#' + o.id);
    }
    if (type === 'file' || type === 'image') return 'File attached';
    return String(v);
  }

  action(a: string) {
    return (
      (
        {
          CREATED: 'Submitted',
          UPDATED: 'Edited',
          APPROVED: 'Approved',
          REJECTED: 'Rejected',
          PENDING: 'Reopened',
          REVIEWED: 'Reviewed',
        } as Record<string, string>
      )[a] ?? a
    );
  }

  review(status: 'APPROVED' | 'REJECTED' | 'PENDING') {
    this.busy.set(true);
    this.error.set('');
    this.api.review(this.s()!.id, status, this.comment).subscribe({
      next: s => {
        this.busy.set(false);
        this.s.set(s);
      },
      error: e => {
        this.busy.set(false);
        this.error.set(serverErrors(e).message);
      },
    });
  }

  remove() {
    this.api.deleteSubmission(this.s()!.id).subscribe({
      next: () => this.router.navigateByUrl('/submissions'),
      error: e => {
        this.confirmDelete.set(false);
        this.error.set(serverErrors(e).message);
      },
    });
  }
}
