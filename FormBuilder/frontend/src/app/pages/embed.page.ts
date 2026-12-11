import { Component, effect, inject, input, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { Api, errorMessage } from '../api.service';
import { FormDef, FormField, buildValidators, initialValue, isInput, isVisible, normalizeField, spanOf } from '../models';
import { FieldView } from '../shared/field-view';

@Component({
  selector: 'app-embed',
  imports: [ReactiveFormsModule, FieldView],
  styles: [`
    :host { display:block; min-height:100vh; padding:24px; box-sizing:border-box; background:#f5f7fb; }
    .embed-wrap { max-width:860px; margin:0 auto; }
    .embed-card { background:#fff; border:1px solid var(--line); border-radius:14px; overflow:hidden; }
    .embed-head { padding:18px 22px; border-bottom:1px solid var(--line); }
    .embed-body { padding:22px; }
    .fields { display:grid; grid-template-columns:repeat(6,minmax(0,1fr)); gap:14px; }
    .notice { margin-top:16px; }
    @media(max-width:600px) { :host{padding:12px}.embed-body{padding:16px} }
  `],
  template: `
    <main class="embed-wrap">
      @if (error()) {
        <div class="card" style="padding:24px"><div class="notice error" role="alert">{{ error() }}</div></div>
      } @else if (def(); as d) {
        <section class="embed-card">
          <header class="embed-head">
            <div class="eyebrow">{{ d.applicationName }}</div>
            <h1 style="margin:5px 0">{{ d.name }}</h1>
            @if (d.attributes.description) { <p class="sub">{{ d.attributes.description }}</p> }
          </header>
          <div class="embed-body">
            @if (!fields().length) {
              <p class="sub">This form does not have any fields yet.</p>
            } @else {
              <form [formGroup]="group()" (ngSubmit)="submit()" novalidate>
                <div class="fields">
                  @for (f of visibleFields(); track f.id) {
                    <app-field [style.grid-column]="span(f)" [field]="f" [control]="ctl(f)" [submitted]="submitted()" />
                  }
                </div>
                <div class="actions" style="margin-top:18px">
                  <button class="btn primary" type="submit" [disabled]="sending()">{{ sending() ? 'Sending…' : (d.attributes.submitLabel || 'Submit') }}</button>
                </div>
              </form>
            }
            @if (success()) {
              <div class="notice success" role="status"><b>Thank you.</b> Your response has been submitted (reference #{{ result() }}).</div>
            }
            @if (invalidMsg()) { <div class="notice error" role="alert">{{ invalidMsg() }}</div> }
          </div>
        </section>
      } @else { <p class="sub">Loading form…</p> }
    </main>
  `,
})
export class EmbedPage {
  private api = inject(Api);
  publicId = input.required<string>();
  def = signal<FormDef | null>(null);
  fields = signal<FormField[]>([]);
  visibleFields = signal<FormField[]>([]);
  group = signal(new FormGroup<Record<string, FormControl>>({}));
  error = signal('');
  submitted = signal(false);
  success = signal(false);
  result = signal('');
  invalidMsg = signal('');
  sending = signal(false);
  span = spanOf;

  constructor() {
    effect(() => {
      const id = this.publicId();
      this.def.set(null);
      this.error.set('');
      this.api.publicForm(id).subscribe({
        next: form => this.init(form),
        error: e => this.error.set(errorMessage(e, 'This form is not published or is no longer available.')),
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
    const group = new FormGroup(controls);
    group.valueChanges.subscribe(() => this.refresh());
    this.def.set(d);
    this.fields.set(fields);
    this.group.set(group);
    this.refresh();
  }

  private refresh() {
    const group = this.group();
    const values = group.getRawValue() as Record<string, unknown>;
    const visible = this.fields().filter(f => isVisible(f, values));
    const names = new Set(visible.map(f => f.name));
    for (const f of this.fields()) {
      const control = group.controls[f.name];
      if (!control) continue;
      const shouldEnable = names.has(f.name) && !f.readonly;
      if (shouldEnable && control.disabled) control.enable({ emitEvent: false });
      if (!shouldEnable && control.enabled) control.disable({ emitEvent: false });
    }
    this.visibleFields.set(visible);
  }

  submit() {
    this.submitted.set(true);
    this.success.set(false);
    this.invalidMsg.set('');
    const group = this.group();
    if (group.invalid) {
      group.markAllAsTouched();
      this.invalidMsg.set('Please fix the highlighted fields.');
      return;
    }
    this.sending.set(true);
    this.api.submitPublicForm(this.publicId(), group.value as Record<string, unknown>).subscribe({
      next: s => {
        this.sending.set(false);
        this.result.set(String(s.id));
        this.success.set(true);
        this.submitted.set(false);
        for (const f of this.fields()) group.controls[f.name]?.reset(initialValue(f));
        this.refresh();
      },
      error: e => {
        this.sending.set(false);
        const fieldErrors = (e as { error?: { fieldErrors?: Record<string, string> } }).error?.fieldErrors;
        if (fieldErrors) {
          for (const [name, msg] of Object.entries(fieldErrors)) group.controls[name]?.setErrors({ server: msg });
          group.markAllAsTouched();
        }
        this.invalidMsg.set(errorMessage(e, 'Your response could not be submitted. Please try again.'));
      },
    });
  }
}
