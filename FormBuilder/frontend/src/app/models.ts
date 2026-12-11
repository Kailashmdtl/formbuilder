import { ValidatorFn, Validators } from '@angular/forms';

export interface User { id: number; firstName: string; lastName: string; email: string; }
export interface AuthResponse { token: string; user: User; }

export interface Application { id: number; name: string; description: string | null; createdAt: string; formCount: number; }
export interface FormSummary { id: number; applicationId: number; name: string; fieldCount: number; createdAt: string; updatedAt: string; }

export interface FormAttributes { description: string; submitLabel: string; }

export interface FormDef {
  id: number;
  applicationId: number;
  applicationName: string;
  name: string;
  attributes: Partial<FormAttributes>;
  fields: FormField[];
  createdAt: string;
  updatedAt: string;
  publicId?: string | null;
  published?: boolean;
  publishedAt?: string | null;
}

export type FieldType =
  | 'text' | 'textarea' | 'number' | 'email' | 'password' | 'phone' | 'date' | 'datetime'
  | 'select' | 'radio' | 'checkbox' | 'file' | 'address' | 'signature' | 'hidden' | 'html' | 'reference';

export type Validation = 'none' | 'email' | 'phone' | 'url' | 'alpha' | 'alphanumeric' | 'digits' | 'custom';
export type Layout = 'full' | 'half' | 'third';

/** One field of a form. This whole object is stored as JSON (form_data / field_config). */
export interface FormField {
  id: string;
  type: FieldType;
  label: string;
  name: string;
  placeholder: string;
  defaultValue: string;
  helpText: string;
  options: string;            // comma separated, for select / radio
  required: boolean;
  readonly: boolean;
  minLength: number | null;   // length validation (text-like fields)
  maxLength: number | null;
  minRange: number | null;    // range validation (number fields)
  maxRange: number | null;
  validation: Validation;     // preset format validation
  pattern: string;            // regex used when validation === 'custom'
  validationMessage: string;  // optional custom error text
  layout: Layout;
  conditionField: string;     // show this field only when conditionField == conditionValue
  conditionValue: string;
  refFormId: number | null;   // 'reference' fields: the form (in the same application) this field links to
}

export interface PaletteItem { type: FieldType; label: string; glyph: string; }

export const PALETTE: PaletteItem[] = [
  { type: 'text', label: 'Text field', glyph: 'Aa' },
  { type: 'textarea', label: 'Textarea', glyph: '¶' },
  { type: 'number', label: 'Number', glyph: '#' },
  { type: 'email', label: 'Email', glyph: '@' },
  { type: 'password', label: 'Password', glyph: '••' },
  { type: 'phone', label: 'Phone', glyph: '☎' },
  { type: 'date', label: 'Date', glyph: '▦' },
  { type: 'datetime', label: 'Date / time', glyph: '◷' },
  { type: 'select', label: 'Select', glyph: '▾' },
  { type: 'radio', label: 'Radio', glyph: '◉' },
  { type: 'checkbox', label: 'Checkbox', glyph: '☑' },
  { type: 'file', label: 'File upload', glyph: '⇪' },
  { type: 'address', label: 'Address', glyph: '⌖' },
  { type: 'signature', label: 'Signature', glyph: '✎' },
  { type: 'hidden', label: 'Hidden field', glyph: '◌' },
  { type: 'html', label: 'Text / content', glyph: '</>' },
  { type: 'reference', label: 'Link to form', glyph: '⇄' },
];

export const VALIDATIONS: { value: Validation; label: string }[] = [
  { value: 'none', label: 'None' },
  { value: 'email', label: 'Email address' },
  { value: 'phone', label: 'Phone number' },
  { value: 'url', label: 'Web address (URL)' },
  { value: 'alpha', label: 'Letters only' },
  { value: 'alphanumeric', label: 'Letters and numbers' },
  { value: 'digits', label: 'Digits only' },
  { value: 'custom', label: 'Custom pattern (regex)' },
];

const PATTERNS: Record<string, { re: RegExp; message: string }> = {
  email: { re: /^[^\s@]+@[^\s@]+\.[^\s@]+$/, message: 'Enter a valid email address.' },
  phone: { re: /^\+?[0-9\s\-()]{7,20}$/, message: 'Enter a valid phone number.' },
  url: { re: /^https?:\/\/[^\s/$.?#].[^\s]*$/i, message: 'Enter a valid URL starting with http:// or https://.' },
  alpha: { re: /^[A-Za-z\s]+$/, message: 'Use letters only.' },
  alphanumeric: { re: /^[A-Za-z0-9\s]+$/, message: 'Use letters and numbers only.' },
  digits: { re: /^[0-9]+$/, message: 'Use digits only.' },
};

export function toName(label: string): string {
  const words = label.replace(/[^A-Za-z0-9 ]+/g, ' ').trim().split(/\s+/).filter(Boolean);
  if (!words.length) return 'field';
  const camel = words.map((w, i) => (i === 0 ? w.toLowerCase() : w[0].toUpperCase() + w.slice(1).toLowerCase())).join('');
  return /^[0-9]/.test(camel) ? 'f' + camel : camel;
}

export function uid(): string {
  return 'f' + Math.random().toString(36).slice(2, 9);
}

export function newField(type: FieldType, label: string, existing: FormField[]): FormField {
  let name = toName(label);
  const taken = new Set(existing.map(f => f.name));
  let n = name, i = 2;
  while (taken.has(n)) n = name + i++;
  name = n;
  return {
    id: uid(), type, label, name,
    placeholder: '', defaultValue: '', helpText: '',
    options: 'Option A, Option B',
    required: false, readonly: false,
    minLength: null, maxLength: null, minRange: null, maxRange: null,
    validation: 'none', pattern: '', validationMessage: '',
    layout: 'full', conditionField: '', conditionValue: '', refFormId: null,
  };
}

/** Fills in defaults for JSON that was saved by an older version of the builder. */
export function normalizeField(f: Partial<FormField>): FormField {
  return { ...newField((f.type ?? 'text') as FieldType, f.label ?? 'Field', []), ...f } as FormField;
}

export function optionList(f: FormField): string[] {
  return (f.options || '').split(',').map(x => x.trim()).filter(Boolean);
}

export function patternFor(f: FormField): { re: RegExp; message: string } | null {
  if (f.validation === 'custom') {
    if (!f.pattern) return null;
    try { return { re: new RegExp(f.pattern), message: f.validationMessage || 'Value does not match the required format.' }; }
    catch { return null; }
  }
  const p = PATTERNS[f.validation];
  return p ? { re: p.re, message: f.validationMessage || p.message } : null;
}

export const TEXTLIKE: FieldType[] = ['text', 'textarea', 'email', 'password', 'phone', 'address', 'signature'];

export function supportsLength(t: FieldType) { return TEXTLIKE.includes(t); }
export function supportsRange(t: FieldType) { return t === 'number'; }
export function supportsPattern(t: FieldType) { return TEXTLIKE.includes(t); }
export function isInput(t: FieldType) { return t !== 'html'; }

export function buildValidators(f: FormField): ValidatorFn[] {
  const v: ValidatorFn[] = [];
  if (f.type === 'checkbox') { if (f.required) v.push(Validators.requiredTrue); return v; }
  if (f.required) v.push(Validators.required);
  if (f.type === 'email') v.push(Validators.email);
  if (supportsLength(f.type)) {
    if (f.minLength != null) v.push(Validators.minLength(f.minLength));
    if (f.maxLength != null) v.push(Validators.maxLength(f.maxLength));
  }
  if (supportsRange(f.type)) {
    if (f.minRange != null) v.push(Validators.min(f.minRange));
    if (f.maxRange != null) v.push(Validators.max(f.maxRange));
  }
  if (supportsPattern(f.type)) {
    const p = patternFor(f);
    if (p) v.push(Validators.pattern(p.re));
  }
  return v;
}

export function initialValue(f: FormField): string | number | boolean | null {
  if (f.type === 'checkbox') return f.defaultValue === 'true';
  if (f.type === 'number') return f.defaultValue !== '' && !isNaN(Number(f.defaultValue)) ? Number(f.defaultValue) : null;
  return f.defaultValue ?? '';
}

export function isVisible(f: FormField, values: Record<string, unknown>): boolean {
  if (!f.conditionField) return true;
  return String(values[f.conditionField] ?? '') === String(f.conditionValue ?? '');
}

export function spanOf(f: FormField): string {
  return f.layout === 'half' ? 'span 3' : f.layout === 'third' ? 'span 2' : 'span 6';
}
