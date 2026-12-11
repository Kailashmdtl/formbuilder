import { DatePipe } from '@angular/common';
import { Component, computed, input, output } from '@angular/core';

/** Coloured status label. */
@Component({
  selector: 'app-status',
  template: `<span class="badge" [class]="'badge ' + status().toLowerCase()">{{ label() }}</span>`,
})
export class StatusBadge {
  status = input.required<string>();
  label = computed(
    () => (({ PENDING: 'Pending', APPROVED: 'Approved', REJECTED: 'Rejected' }) as Record<string, string>)[this.status()] ?? this.status(),
  );
}

/** Small stat tile. */
@Component({
  selector: 'app-stat',
  template: `<div class="stat card">
    <div class="stat-label">{{ label() }}</div>
    <div class="stat-value" [class]="'stat-value ' + tone()">{{ value() }}</div>
  </div>`,
})
export class StatTile {
  label = input.required<string>();
  value = input.required<number | string>();
  tone = input<string>('');
}

/** Horizontal stacked bars: pending / approved / rejected per form. */
@Component({
  selector: 'app-form-chart',
  template: ` <div class="chart" role="img" [attr.aria-label]="summary()">
    @for (r of rows(); track r.key) {
      <div class="chart-row">
        <div class="chart-name" [title]="r.name">{{ r.name }}</div>
        <div class="chart-track">
          @if (r.total) {
            <span class="seg pending" [style.width.%]="(r.pending / max()) * 100" [title]="r.pending + ' pending'"></span>
            <span class="seg approved" [style.width.%]="(r.approved / max()) * 100" [title]="r.approved + ' approved'"></span>
            <span class="seg rejected" [style.width.%]="(r.rejected / max()) * 100" [title]="r.rejected + ' rejected'"></span>
          }
        </div>
        <div class="chart-total">{{ r.total }}</div>
      </div>
    } @empty {
      <p class="sub">No forms.</p>
    }
    <div class="legend">
      <span><i class="seg pending"></i>Pending</span><span><i class="seg approved"></i>Approved</span
      ><span><i class="seg rejected"></i>Rejected</span>
    </div>
  </div>`,
})
export class FormChart {
  data = input.required<{ formKey: string; name: string; total: number; pending: number; approved: number; rejected: number }[]>();
  rows = computed(() => this.data().map(d => ({ key: d.formKey, ...d })));
  max = computed(() => Math.max(1, ...this.data().map(d => d.total)));
  summary = computed(() =>
    this.data()
      .map(d => `${d.name}: ${d.total} (${d.pending} pending, ${d.approved} approved, ${d.rejected} rejected)`)
      .join('; '),
  );
}

/** Modal dialog. */
@Component({
  selector: 'app-dialog',
  template: ` <div class="backdrop" (click)="closed.emit()"></div>
    <div class="dialog card" role="dialog" aria-modal="true" [attr.aria-label]="title()">
      <div class="page-head" style="margin-bottom:12px">
        <h2 style="margin:0">{{ title() }}</h2>
        <button class="btn small" type="button" (click)="closed.emit()" aria-label="Close">✕</button>
      </div>
      <ng-content />
    </div>`,
})
export class Dialog {
  title = input.required<string>();
  closed = output<void>();
}

/** Previous / next pager. */
@Component({
  selector: 'app-pager',
  template: ` <div class="pager">
    <span class="sub">{{ total() }} result(s)</span>
    <button class="btn small" type="button" [disabled]="page() === 0" (click)="go.emit(page() - 1)">Previous</button>
    <span class="sub">Page {{ page() + 1 }} of {{ pages() }}</span>
    <button class="btn small" type="button" [disabled]="page() + 1 >= pages()" (click)="go.emit(page() + 1)">Next</button>
  </div>`,
})
export class Pager {
  page = input.required<number>();
  total = input.required<number>();
  size = input(20);
  go = output<number>();
  pages = computed(() => Math.max(1, Math.ceil(this.total() / this.size())));
}

export function personName(o: { firstName: string | null; lastName: string | null; email: string } | null | undefined) {
  if (!o) return '';
  const n = [o.firstName, o.lastName].filter(Boolean).join(' ');
  return n || o.email;
}

export const UI = [StatusBadge, StatTile, FormChart, Dialog, Pager, DatePipe];
