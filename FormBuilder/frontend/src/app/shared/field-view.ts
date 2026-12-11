import { NgTemplateOutlet } from '@angular/common';
import { Component, computed, input } from '@angular/core';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { FormField, initialValue, optionList, patternFor } from '../models';

/**
 * Renders one form field from its JSON definition.
 * Without a control (builder canvas) it is a disabled look-alike; with a control (preview) it is live.
 */
@Component({
  selector: 'app-field',
  imports: [ReactiveFormsModule, NgTemplateOutlet],
  styles: [':host{display:block;margin-bottom:12px}.cb{display:flex;align-items:center;gap:8px}'],
  template: `
    @let f = field();
    @let c = ctrl();
    @switch (f.type) {
      @case ('html') {
        <div class="notice" style="margin:0">{{ f.defaultValue || f.label }}</div>
      }
      @case ('hidden') {
        @if (!control()) { <div class="notice" style="margin:0">Hidden field · {{ f.name }}</div> }
      }
      @case ('checkbox') {
        <div class="cb">
          <input type="checkbox" [id]="uid()" [formControl]="c">
          <label [for]="uid()">{{ f.label }}@if (f.required) { <span> *</span> }</label>
        </div>
      }
      @case ('radio') {
        <span class="field-label">{{ f.label }}@if (f.required) { <span> *</span> }</span>
        @for (o of options(); track o) {
          <label class="inline"><input type="radio" [name]="uid()" [value]="o" [formControl]="c"> {{ o }}</label>
        }
      }
      @case ('reference') {
        <label class="field-label" [for]="uid()">{{ f.label }}@if (f.required) { <span> *</span> }</label>
        <input class="field" type="number" min="1" [class.invalid]="messages().length" [id]="uid()"
               [placeholder]="'ID of the linked record'" [formControl]="c">
        <div class="help">Links to a record of another form. The generated application shows a drop-down list here.</div>
      }
      @case ('select') {
        <label class="field-label" [for]="uid()">{{ f.label }}@if (f.required) { <span> *</span> }</label>
        <select class="field" [class.invalid]="messages().length" [id]="uid()" [formControl]="c">
          <option value="">{{ f.placeholder || 'Choose an option' }}</option>
          @for (o of options(); track o) { <option [value]="o">{{ o }}</option> }
        </select>
      }
      @case ('file') {
        <label class="field-label" [for]="uid()">{{ f.label }}@if (f.required) { <span> *</span> }</label>
        <input type="file" class="field" [class.invalid]="messages().length" [id]="uid()" [disabled]="!control()"
               (change)="onFile($event)">
      }
      @case ('textarea') { <ng-container [ngTemplateOutlet]="area" /> }
      @case ('address') { <ng-container [ngTemplateOutlet]="area" /> }
      @case ('signature') { <ng-container [ngTemplateOutlet]="area" /> }
      @case ('number') {
        <label class="field-label" [for]="uid()">{{ f.label }}@if (f.required) { <span> *</span> }</label>
        <input class="field" type="number" [class.invalid]="messages().length" [id]="uid()"
               [placeholder]="f.placeholder" [attr.readonly]="f.readonly ? '' : null" [formControl]="c">
      }
      @default {
        <label class="field-label" [for]="uid()">{{ f.label }}@if (f.required) { <span> *</span> }</label>
        <input class="field" [class.invalid]="messages().length" [id]="uid()" [type]="htmlType()"
               [placeholder]="f.placeholder" [attr.readonly]="f.readonly ? '' : null" [formControl]="c">
      }
    }
    @if (f.helpText && f.type !== 'html') { <div class="help">{{ f.helpText }}</div> }
    @for (m of messages(); track m) { <div class="err" role="alert">{{ m }}</div> }

    <ng-template #area>
      <label class="field-label" [for]="uid()">{{ field().label }}@if (field().required) { <span> *</span> }</label>
      <textarea class="field" [class.invalid]="messages().length" [id]="uid()" [rows]="field().type === 'signature' ? 2 : 3"
                [placeholder]="field().placeholder" [attr.readonly]="field().readonly ? '' : null" [formControl]="ctrl()"></textarea>
    </ng-template>
  `,
})
export class FieldView {
  field = input.required<FormField>();
  control = input<FormControl | null>(null);
  submitted = input(false);

  uid = computed(() => 'fld-' + (this.control() ? 'live-' : 'design-') + this.field().id);
  options = computed(() => optionList(this.field()));
  ctrl = computed(() => this.control() ?? new FormControl({ value: initialValue(this.field()), disabled: true }));

  htmlType() {
    const t = this.field().type;
    return ({ number: 'number', email: 'email', password: 'password', phone: 'tel', date: 'date', datetime: 'datetime-local' } as Record<string, string>)[t] ?? 'text';
  }

  onFile(e: Event) {
    const c = this.control();
    if (!c) return;
    const files = (e.target as HTMLInputElement).files;
    c.setValue(files?.[0]?.name ?? '');
    c.markAsTouched();
  }

  messages(): string[] {
    const c = this.control();
    if (!c || !c.errors || !(c.touched || this.submitted())) return [];
    const f = this.field(), e = c.errors, out: string[] = [];
    if (e['required']) out.push(`${f.label} is required.`);
    if (e['minlength']) out.push(`${f.label} must be at least ${e['minlength'].requiredLength} characters.`);
    if (e['maxlength']) out.push(`${f.label} must be at most ${e['maxlength'].requiredLength} characters.`);
    if (e['min']) out.push(`${f.label} must be at least ${e['min'].min}.`);
    if (e['max']) out.push(`${f.label} must be at most ${e['max'].max}.`);
    if (e['email']) out.push('Enter a valid email address.');
    if (e['pattern']) out.push(patternFor(f)?.message ?? 'Value does not match the required format.');
    if (e['server']) out.push(String(e['server']));
    return out;
  }
}
