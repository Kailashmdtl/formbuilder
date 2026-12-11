import { Component, effect, inject, input, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Api, errorMessage } from '../api.service';
import { FormDef, FormField, buildValidators, initialValue, isInput, isVisible, normalizeField, spanOf } from '../models';
import { FieldView } from '../shared/field-view';

@Component({
  selector: 'app-preview',
  imports: [ReactiveFormsModule, RouterLink, FieldView],
  template: `
    @if (error()) {
      <div class="notice error">{{ error() }}</div>
    } @else if (def(); as d) {
      <div class="page-head">
        <div>
          <div class="crumbs"><a routerLink="/apps">Applications</a> / <a [routerLink]="['/apps', appId()]">{{ d.applicationName }}</a> / Preview</div>
          <h1>Form preview</h1>
          <p class="sub">Rendered from the form JSON saved in the database.</p>
        </div>
        <div class="actions">
          <button class="btn" type="button" (click)="showJson.set(!showJson())">{{ showJson() ? 'Hide JSON' : 'View JSON' }}</button>
          <button class="btn" type="button" (click)="reset()">Reset</button>
          <a class="btn primary" [routerLink]="['/apps', appId(), 'forms', formId()]">← Back to builder</a>
        </div>
      </div>

      <div class="card preview-shell">
        <div class="preview-bar">{{ d.applicationName }} / {{ d.name }} / Preview</div>
        <div class="preview-body">
          <div class="eyebrow">FORM</div>
          <h2 style="font-size:24px">{{ d.name }}</h2>
          @if (d.attributes.description) { <p class="sub">{{ d.attributes.description }}</p> }

          @if (!fields().length) {
            <div class="empty">This form has no fields yet. Go back to the builder and add some.</div>
          } @else {
            <form [formGroup]="group()" (ngSubmit)="submit()" novalidate style="margin-top:18px">
              <div class="fields">
                @for (f of visibleFields(); track f.id) {
                  <app-field [style.grid-column]="span(f)" [field]="f" [control]="ctl(f)" [submitted]="submitted()" />
                }
              </div>
              <div class="actions" style="margin-top:14px">
                <button class="btn primary" type="submit">{{ d.attributes.submitLabel || 'Submit' }}</button>
              </div>
            </form>
          }

          @if (result(); as r) {
            <div class="notice success" style="margin-top:18px">
              <b>Test submission is valid.</b> Nothing was stored — this preview only checks the form.
              <pre class="code" style="margin-top:10px">{{ r }}</pre>
            </div>
          }
          @if (invalidMsg()) { <div class="notice error" style="margin-top:18px" role="alert">{{ invalidMsg() }}</div> }
        </div>
      </div>

      @if (showJson()) {
        <h3 style="margin-top:20px">Stored form definition</h3>
        <pre class="code">{{ json() }}</pre>
      }
    } @else {
      <p class="sub">Loading…</p>
    }`,
})
export class PreviewPage {
  private api = inject(Api);
  appId = input.required<string>();
  formId = input.required<string>();

  def = signal<FormDef | null>(null);
  fields = signal<FormField[]>([]);
  visibleFields = signal<FormField[]>([]);
  group = signal(new FormGroup<Record<string, FormControl>>({}));
  error = signal('');
  showJson = signal(false);
  submitted = signal(false);
  result = signal('');
  invalidMsg = signal('');
  json = signal('');
  span = spanOf;

  constructor() {
    effect(() => {
      const id = this.formId();
      this.def.set(null);
      this.error.set('');
      this.api.form(id).subscribe({
        next: d => this.init(d),
        error: e => this.error.set(errorMessage(e, 'Form not found.')),
      });
    });
  }

  ctl(f: FormField) { return this.group().controls[f.name] ?? null; }

  private init(d: FormDef) {
    const fields = (d.fields ?? []).map(normalizeField);
    const controls: Record<string, FormControl> = {};
    for (const f of fields.filter(x => isInput(x.type))) {
      controls[f.name] = new FormControl(initialValue(f), { validators: buildValidators(f), nonNullable: false });
      if (f.readonly) controls[f.name].disable({ emitEvent: false });
    }
    const g = new FormGroup(controls);
    g.valueChanges.subscribe(() => this.refresh());
    this.def.set(d);
    this.fields.set(fields);
    this.group.set(g);
    this.json.set(JSON.stringify({ name: d.name, attributes: d.attributes, fields: d.fields }, null, 2));
    this.refresh();
  }

  /** Applies "show when" rules: hidden fields are disabled so they are neither validated nor submitted. */
  private refresh() {
    const g = this.group();
    const values = g.getRawValue() as Record<string, unknown>;
    const visible = this.fields().filter(f => isVisible(f, values));
    const names = new Set(visible.map(f => f.name));
    for (const f of this.fields()) {
      const c = g.controls[f.name];
      if (!c) continue;
      const shouldEnable = names.has(f.name) && !f.readonly;
      if (shouldEnable && c.disabled) c.enable({ emitEvent: false });
      if (!shouldEnable && c.enabled) c.disable({ emitEvent: false });
    }
    const prev = this.visibleFields();
    if (prev.length !== visible.length || prev.some((f, i) => f !== visible[i])) this.visibleFields.set(visible);
  }

  submit() {
    this.submitted.set(true);
    this.result.set('');
    const g = this.group();
    if (g.invalid) {
      g.markAllAsTouched();
      this.invalidMsg.set('Please fix the highlighted fields.');
      return;
    }
    this.invalidMsg.set('');
    this.result.set(JSON.stringify(g.value, null, 2));
  }

  reset() {
    const g = this.group();
    for (const f of this.fields()) g.controls[f.name]?.reset(initialValue(f));
    g.markAsUntouched();
    this.submitted.set(false);
    this.result.set('');
    this.invalidMsg.set('');
    this.refresh();
  }
}
