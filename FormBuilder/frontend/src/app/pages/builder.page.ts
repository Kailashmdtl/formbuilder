import { Component, computed, effect, inject, input, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { Api, errorMessage } from '../api.service';
import {
  FieldType, FormAttributes, FormDef, FormField, FormSummary, Layout, PALETTE, VALIDATIONS, Validation,
  newField, normalizeField, spanOf, toName, uid, supportsLength, supportsPattern, supportsRange,
} from '../models';
import { FieldView } from '../shared/field-view';

type TextKey = 'label' | 'name' | 'placeholder' | 'defaultValue' | 'helpText' | 'options' | 'pattern'
  | 'validationMessage' | 'conditionField' | 'conditionValue';
type NumKey = 'minLength' | 'maxLength' | 'minRange' | 'maxRange';
type BoolKey = 'required' | 'readonly';
type Tab = 'display' | 'data' | 'validation' | 'layout' | 'logic';

@Component({
  selector: 'app-builder',
  imports: [FieldView, RouterLink],
  styles: [`
    .bar { display: flex; align-items: center; gap: 14px; flex-wrap: wrap; margin-bottom: 14px; }
    .bar .title { flex: 1; min-width: 220px; }
    .bar .title input { font: 800 22px "Manrope", sans-serif; border: 1px solid transparent; background: transparent; border-radius: 8px; padding: 4px 8px; width: 100%; letter-spacing: -.4px; }
    .bar .title input:hover, .bar .title input:focus { border-color: #cfd7e6; background: #fff; }
    .designer { display: grid; grid-template-columns: 210px minmax(0, 1fr) 300px; gap: 16px; align-items: start; }
    @media (max-width: 1100px) { .designer { grid-template-columns: 1fr; } }
    .panel { background: #fff; border: 1px solid var(--line); border-radius: 14px; padding: 16px; }
    .palette { position: sticky; top: 16px; max-height: calc(100vh - 32px); overflow: auto; }
    .tool { width: 100%; display: flex; align-items: center; gap: 10px; text-align: left; border: 1px solid var(--line); background: #fff; border-radius: 9px; padding: 8px 10px; margin-bottom: 6px; cursor: grab; font-weight: 500; }
    .tool:hover { border-color: var(--blue); background: #f4f7ff; }
    .tool:active { cursor: grabbing; }
    .glyph { width: 26px; height: 26px; border-radius: 7px; background: #eaefff; color: var(--blue-dark); display: inline-grid; place-items: center; font-size: 12px; font-weight: 800; flex: none; }
    .canvas { min-height: 420px; }
    .dropzone { min-height: 300px; border: 2px dashed transparent; border-radius: 12px; padding: 4px; transition: border-color .15s, background .15s; }
    .dropzone.active { border-color: #b5c6fb; background: #f6f8ff; }
    .citem { position: relative; border: 1px solid transparent; border-radius: 10px; padding: 10px 12px 2px; cursor: grab; background: #fff; margin-bottom: 4px; }
    .citem:hover { border-color: #cfd7e6; }
    .citem.selected { border-color: var(--blue); background: #f8faff; box-shadow: 0 0 0 3px #dbe5ff; }
    .citem.before { box-shadow: -4px 0 0 0 var(--blue); }
    .citem .meta { display: flex; justify-content: space-between; align-items: center; font-size: 11px; color: var(--muted); margin-bottom: 6px; }
    .citem .tools { display: none; gap: 4px; }
    .citem:hover .tools, .citem.selected .tools { display: inline-flex; }
    .citem app-field { pointer-events: none; }
    .endline { height: 0; border-top: 3px solid var(--blue); border-radius: 3px; margin-top: 6px; grid-column: 1 / -1; }
    .tabs { display: flex; flex-wrap: wrap; gap: 4px; margin-bottom: 14px; }
    .tabs button { border: 0; background: #f0f3fa; border-radius: 7px; padding: 5px 10px; font-size: 12px; font-weight: 600; color: var(--muted); }
    .tabs button.active { background: var(--blue); color: #fff; }
    .row2 { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; }
    .toast { position: fixed; bottom: 22px; right: 22px; background: var(--navy); color: #fff; padding: 11px 18px; border-radius: 10px; box-shadow: 0 8px 30px rgba(0,0,0,.25); z-index: 60; }
    .toast.error { background: var(--red); }
    .publish-panel { margin: 0 0 16px; padding: 16px; border: 1px solid var(--line); border-radius: 12px; background: #fff; }
    .publish-url { width: 100%; box-sizing: border-box; padding: 10px; border: 1px solid var(--line); border-radius: 8px; margin: 8px 0; }
    .embed-code { width: 100%; min-height: 76px; box-sizing: border-box; padding: 10px; border: 1px solid var(--line); border-radius: 8px; font: 12px monospace; }
  `],
  template: `
    @if (loadError()) {
      <div class="notice error">{{ loadError() }}</div>
      <a class="btn" [routerLink]="['/apps', appId()]">Back to forms</a>
    } @else if (form()) {
      <div class="crumbs"><a routerLink="/apps">Applications</a> / <a [routerLink]="['/apps', appId()]">{{ form()!.applicationName }}</a> / Form builder</div>
      <div class="bar">
        <div class="title">
          <input aria-label="Form name" [value]="name()" (input)="setName($event)" placeholder="Form name">
        </div>
        <div class="actions">
          <button class="btn" type="button" (click)="undoAction()" [disabled]="!canUndo()">Undo</button>
          <button class="btn" type="button" (click)="redoAction()" [disabled]="!canRedo()">Redo</button>
          <button class="btn" type="button" (click)="showJson.set(!showJson())">{{ showJson() ? 'Hide JSON' : 'View JSON' }}</button>
          <button class="btn" type="button" (click)="save()" [disabled]="saving()">{{ saving() ? 'Saving…' : (dirty() ? 'Save form' : 'Saved') }}</button>
          <button class="btn" type="button" (click)="publish()" [disabled]="saving() || publishing()">{{ publishing() ? 'Publishing…' : (isPublished() ? 'Export / Manage' : 'Publish / Export') }}</button>
          <button class="btn primary" type="button" (click)="preview()" [disabled]="saving()">Preview</button>
        </div>
      </div>

      @if (showPublishPanel()) {
        <section class="publish-panel">
          <div class="actions" style="justify-content:space-between">
            <div><b>{{ isPublished() ? 'Your form is published' : 'Publishing status' }}</b><p class="sub mini">Use this URL in another website or Angular application.</p></div>
            <button class="btn small" type="button" (click)="showPublishPanel.set(false)">Close</button>
          </div>
          @if (publishedUrl()) {
            <label class="field-label" for="public-form-url">Public form URL</label>
            <input id="public-form-url" class="publish-url" readonly [value]="publishedUrl()">
            <div class="actions"><button class="btn" type="button" (click)="copyText(publishedUrl())">Copy URL</button><a class="btn" [href]="publishedUrl()" target="_blank" rel="noopener">Open published form</a></div>
            <label class="field-label" for="iframe-code" style="display:block;margin-top:14px">Embed code (paste into the other application's HTML)</label>
            <textarea id="iframe-code" class="embed-code" readonly [value]="embedCode()"></textarea>
            <div class="actions" style="margin-top:8px"><button class="btn" type="button" (click)="copyText(embedCode())">Copy embed code</button>
              @if (isPublished()) { <button class="btn danger" type="button" (click)="unpublish()" [disabled]="publishing()">Unpublish form</button> }</div>
            <p class="sub mini" style="margin-top:10px">The form definition is hosted by this FormBuilder. Updating and saving it changes what visitors see at this same URL. Unpublishing disables public access.</p>
          } @else { <p class="sub">Publish the form to generate its public URL.</p> }
        </section>
      }

      <div class="designer">
        <!-- palette -->
        <aside class="panel palette">
          <h2>Components</h2>
          <p class="sub mini">Drag onto the canvas, or click to add.</p>
          @for (p of palette; track p.type) {
            <button type="button" class="tool" draggable="true" (dragstart)="dragNew($event, p.type)"
                    (dragend)="dragEnd()" (click)="add(p.type)">
              <span class="glyph">{{ p.glyph }}</span> {{ p.label }}
            </button>
          }
        </aside>

        <!-- canvas -->
        <section>
          <div class="panel canvas">
            <div class="eyebrow">VISUAL FORM BUILDER</div>
            <h2 style="margin-bottom:4px">{{ name() || 'Untitled form' }}</h2>
            <p class="sub mini">{{ fields().length }} {{ fields().length === 1 ? 'field' : 'fields' }} · drag to reorder · click a field to edit its settings</p>
            <hr style="border:0;border-top:1px solid var(--line);margin:14px 0">
            <div class="dropzone" [class.active]="dragging()" (dragover)="over($event)" (dragleave)="leave($event)" (drop)="drop($event)">
              @if (!fields().length) {
                <div class="empty">Drag components here or click one in the palette.</div>
              }
              <div class="fields">
                @for (f of fields(); track f.id; let i = $index) {
                  <div class="citem" [class.selected]="f.id === selectedId()" [class.before]="dropIndex() === i"
                       [style.grid-column]="span(f)" draggable="true" tabindex="0"
                       (dragstart)="dragMove($event, f.id)" (dragend)="dragEnd()"
                       (click)="select(f.id)" (keydown.enter)="select(f.id)">
                    <div class="meta">
                      <span>{{ f.type }} · {{ f.name }}</span>
                      <span class="tools">
                        <button class="btn small" type="button" title="Move up" (click)="move(f.id, -1); $event.stopPropagation()">↑</button>
                        <button class="btn small" type="button" title="Move down" (click)="move(f.id, 1); $event.stopPropagation()">↓</button>
                        <button class="btn small" type="button" title="Duplicate" (click)="duplicate(f.id); $event.stopPropagation()">⧉</button>
                        <button class="btn small danger" type="button" title="Delete" (click)="remove(f.id); $event.stopPropagation()">✕</button>
                      </span>
                    </div>
                    <app-field [field]="f" />
                  </div>
                }
                @if (dropIndex() === fields().length && fields().length) { <div class="endline"></div> }
              </div>
            </div>
          </div>
          @if (showJson()) {
            <h3 style="margin-top:16px">Form JSON (this is what is stored in the database)</h3>
            <pre class="code">{{ json() }}</pre>
          }
        </section>

        <!-- properties -->
        <aside class="panel">
          <h2>Configuration</h2>
          @if (selected(); as s) {
            <div class="tabs">
              @for (t of tabs; track t.id) {
                <button type="button" [class.active]="tab() === t.id" (click)="tab.set(t.id)">{{ t.label }}</button>
              }
            </div>
            <p class="hint sub mini">Selected: {{ s.type }} · changes apply to this field.</p>

            @switch (tab()) {
              @case ('display') {
                <div class="form-row"><label class="field-label" for="p-label">Label</label>
                  <input id="p-label" class="field" [value]="s.label" (input)="onText('label', $event)"></div>
                @if (s.type !== 'html' && s.type !== 'hidden' && s.type !== 'checkbox' && s.type !== 'radio' && s.type !== 'file') {
                  <div class="form-row"><label class="field-label" for="p-ph">Placeholder</label>
                    <input id="p-ph" class="field" [value]="s.placeholder" (input)="onText('placeholder', $event)"></div>
                }
                <div class="form-row"><label class="field-label" for="p-help">Help text</label>
                  <input id="p-help" class="field" [value]="s.helpText" (input)="onText('helpText', $event)"></div>
              }
              @case ('data') {
                <div class="form-row"><label class="field-label" for="p-name">Field name (JSON key)</label>
                  <input id="p-name" class="field" [class.invalid]="nameError()" [value]="s.name" (input)="onText('name', $event)">
                  @if (nameError(); as ne) { <div class="err">{{ ne }}</div> }</div>
                @if (s.type === 'reference') {
                  <div class="form-row"><label class="field-label" for="p-ref">Linked form</label>
                    <select id="p-ref" class="field" [class.invalid]="!s.refFormId" (change)="onRef($event)">
                      <option value="" [selected]="!s.refFormId">— choose a form —</option>
                      @for (o of appForms(); track o.id) { <option [value]="o.id" [selected]="s.refFormId === o.id">{{ o.name }}</option> }
                    </select>
                    <div class="help">Each record of this form will point to one record of the linked form (a foreign key in the generated database).</div></div>
                }
                @if (s.type === 'select' || s.type === 'radio') {
                  <div class="form-row"><label class="field-label" for="p-opt">Options (comma separated)</label>
                    <input id="p-opt" class="field" [value]="s.options" (input)="onText('options', $event)"></div>
                }
                <div class="form-row">
                  <label class="field-label" for="p-def">{{ s.type === 'html' ? 'Content text' : 'Default value' }}</label>
                  @if (s.type === 'html') {
                    <textarea id="p-def" class="field" rows="3" [value]="s.defaultValue" (input)="onText('defaultValue', $event)"></textarea>
                  } @else {
                    <input id="p-def" class="field" [value]="s.defaultValue" (input)="onText('defaultValue', $event)">
                  }
                  @if (s.type === 'checkbox') { <div class="help">Use "true" to start checked.</div> }
                </div>
              }
              @case ('validation') {
                @if (s.type !== 'html' && s.type !== 'hidden') {
                  <div class="checkline"><input id="p-req" type="checkbox" [checked]="s.required" (change)="onBool('required', $event)">
                    <label for="p-req">Required</label></div>
                  <div class="checkline"><input id="p-ro" type="checkbox" [checked]="s.readonly" (change)="onBool('readonly', $event)">
                    <label for="p-ro">Read only</label></div>
                  @if (hasLength(s.type)) {
                    <div class="row2" style="margin-top:10px">
                      <div class="form-row"><label class="field-label" for="p-minl">Min length</label>
                        <input id="p-minl" class="field" type="number" min="0" [value]="s.minLength ?? ''" (input)="onNum('minLength', $event)"></div>
                      <div class="form-row"><label class="field-label" for="p-maxl">Max length</label>
                        <input id="p-maxl" class="field" type="number" min="0" [value]="s.maxLength ?? ''" (input)="onNum('maxLength', $event)"></div>
                    </div>
                  }
                  @if (hasRange(s.type)) {
                    <div class="row2" style="margin-top:10px">
                      <div class="form-row"><label class="field-label" for="p-minr">Min range</label>
                        <input id="p-minr" class="field" type="number" [value]="s.minRange ?? ''" (input)="onNum('minRange', $event)"></div>
                      <div class="form-row"><label class="field-label" for="p-maxr">Max range</label>
                        <input id="p-maxr" class="field" type="number" [value]="s.maxRange ?? ''" (input)="onNum('maxRange', $event)"></div>
                    </div>
                  }
                  @if (hasPattern(s.type)) {
                    <div class="form-row"><label class="field-label" for="p-val">Format validation</label>
                      <select id="p-val" class="field" (change)="onSelect('validation', $event)">
                        @for (v of validations; track v.value) { <option [value]="v.value" [selected]="s.validation === v.value">{{ v.label }}</option> }
                      </select></div>
                    @if (s.validation === 'custom') {
                      <div class="form-row"><label class="field-label" for="p-pat">Regular expression</label>
                        <input id="p-pat" class="field" placeholder="^[A-Z]{3}[0-9]{4}$" [value]="s.pattern" (input)="onText('pattern', $event)"></div>
                    }
                    @if (s.validation !== 'none') {
                      <div class="form-row"><label class="field-label" for="p-msg">Error message (optional)</label>
                        <input id="p-msg" class="field" [value]="s.validationMessage" (input)="onText('validationMessage', $event)"></div>
                    }
                  }
                } @else {
                  <p class="sub mini">This component has no validation settings.</p>
                }
              }
              @case ('layout') {
                <div class="form-row"><label class="field-label" for="p-lay">Width</label>
                  <select id="p-lay" class="field" (change)="onSelect('layout', $event)">
                    <option value="full" [selected]="s.layout === 'full'">Full width</option>
                    <option value="half" [selected]="s.layout === 'half'">Half width</option>
                    <option value="third" [selected]="s.layout === 'third'">Third width</option>
                  </select></div>
              }
              @case ('logic') {
                <p class="sub mini">Show this field only when another field has a given value.</p>
                <div class="form-row"><label class="field-label" for="p-cf">Show when field</label>
                  <select id="p-cf" class="field" (change)="onSelect('conditionField', $event)">
                    <option value="" [selected]="!s.conditionField">— always show —</option>
                    @for (o of otherFields(); track o.id) { <option [value]="o.name" [selected]="s.conditionField === o.name">{{ o.label }} ({{ o.name }})</option> }
                  </select></div>
                @if (s.conditionField) {
                  <div class="form-row"><label class="field-label" for="p-cv">Equals value</label>
                    <input id="p-cv" class="field" [value]="s.conditionValue" (input)="onText('conditionValue', $event)">
                    <div class="help">For a checkbox use true or false.</div></div>
                }
              }
            }
            <hr style="border:0;border-top:1px solid var(--line);margin:14px 0">
            <button class="btn danger small" type="button" (click)="remove(s.id)">Delete field</button>
          } @else {
            <p class="sub mini">Select a field on the canvas to edit it. Form settings:</p>
            <div class="form-row"><label class="field-label" for="a-desc">Description</label>
              <textarea id="a-desc" class="field" rows="3" [value]="attributes().description" (input)="setAttr('description', $event)"></textarea></div>
            <div class="form-row"><label class="field-label" for="a-sub">Submit button label</label>
              <input id="a-sub" class="field" [value]="attributes().submitLabel" (input)="setAttr('submitLabel', $event)"></div>
          }
        </aside>
      </div>

      @if (toast(); as t) { <div class="toast" [class.error]="t.error" role="status">{{ t.text }}</div> }
    } @else {
      <p class="sub">Loading…</p>
    }`,
})
export class BuilderPage {
  private api = inject(Api);
  private router = inject(Router);

  appId = input.required<string>();
  formId = input.required<string>();

  readonly palette = PALETTE;
  readonly validations = VALIDATIONS;
  readonly tabs: { id: Tab; label: string }[] = [
    { id: 'display', label: 'Display' }, { id: 'data', label: 'Data' }, { id: 'validation', label: 'Validation' },
    { id: 'layout', label: 'Layout' }, { id: 'logic', label: 'Conditional' },
  ];

  form = signal<FormDef | null>(null);
  appForms = signal<FormSummary[]>([]);
  loadError = signal('');
  name = signal('');
  attributes = signal<FormAttributes>({ description: '', submitLabel: 'Submit' });
  fields = signal<FormField[]>([]);
  selectedId = signal<string | null>(null);
  tab = signal<Tab>('display');
  showJson = signal(false);
  dirty = signal(false);
  saving = signal(false);
  publishing = signal(false);
  isPublished = signal(false);
  showPublishPanel = signal(false);
  publishedUrl = signal('');
  embedCode = signal('');
  dragging = signal(false);
  dropIndex = signal<number | null>(null);
  toast = signal<{ text: string; error: boolean } | null>(null);

  canUndo = signal(false);
  canRedo = signal(false);
  private undoStack: string[] = [];
  private redoStack: string[] = [];
  private lastKey = '';
  private lastTime = 0;
  private dragData = '';
  private toastTimer: ReturnType<typeof setTimeout> | undefined;

  selected = computed(() => this.fields().find(f => f.id === this.selectedId()) ?? null);
  otherFields = computed(() => this.fields().filter(f => f.id !== this.selectedId() && f.type !== 'html'));
  json = computed(() => JSON.stringify({ name: this.name(), attributes: this.attributes(), fields: this.fields() }, null, 2));
  nameError = computed(() => {
    const s = this.selected();
    if (!s) return '';
    if (!/^[A-Za-z_][A-Za-z0-9_]*$/.test(s.name)) return 'Use letters, numbers and underscores; start with a letter.';
    if (this.fields().some(f => f.id !== s.id && f.name === s.name)) return 'Another field already uses this name.';
    return '';
  });

  constructor() {
    effect(() => {
      const id = this.formId();
      this.form.set(null);
      this.loadError.set('');
      this.showPublishPanel.set(false);
      this.publishedUrl.set('');
      this.embedCode.set('');
      this.isPublished.set(false);
      this.api.forms(this.appId()).subscribe({ next: l => this.appForms.set(l), error: () => this.appForms.set([]) });
      this.api.form(id).subscribe({
        next: f => {
          this.form.set(f);
          this.isPublished.set(!!f.published);
          if (f.published && f.publicId) {
            const url = `${window.location.origin}/embed/${f.publicId}`;
            this.publishedUrl.set(url);
            this.embedCode.set(this.makeEmbedCode(url, f.name));
          }
          this.name.set(f.name);
          this.attributes.set({ description: f.attributes?.description ?? '', submitLabel: f.attributes?.submitLabel ?? 'Submit' });
          this.fields.set((f.fields ?? []).map(normalizeField));
          this.selectedId.set(null);
          this.undoStack = []; this.redoStack = [];
          this.canUndo.set(false); this.canRedo.set(false);
          this.dirty.set(false);
        },
        error: e => this.loadError.set(errorMessage(e, 'Form not found.')),
      });
    });
  }

  span = spanOf;
  hasLength = supportsLength;
  hasRange = supportsRange;
  hasPattern = supportsPattern;

  // ---------- history ----------
  private checkpoint(key = '') {
    const now = Date.now();
    const coalesce = key && key === this.lastKey && now - this.lastTime < 1200;
    this.lastKey = key; this.lastTime = now;
    if (!coalesce) {
      this.undoStack.push(JSON.stringify(this.fields()));
      if (this.undoStack.length > 60) this.undoStack.shift();
      this.redoStack = [];
      this.canUndo.set(true); this.canRedo.set(false);
    }
    this.dirty.set(true);
  }

  undoAction() {
    const prev = this.undoStack.pop();
    if (prev === undefined) return;
    this.redoStack.push(JSON.stringify(this.fields()));
    this.restore(prev);
  }

  redoAction() {
    const next = this.redoStack.pop();
    if (next === undefined) return;
    this.undoStack.push(JSON.stringify(this.fields()));
    this.restore(next);
  }

  private restore(json: string) {
    const list = JSON.parse(json) as FormField[];
    this.fields.set(list);
    if (!list.some(f => f.id === this.selectedId())) this.selectedId.set(null);
    this.canUndo.set(this.undoStack.length > 0);
    this.canRedo.set(this.redoStack.length > 0);
    this.lastKey = '';
    this.dirty.set(true);
  }

  // ---------- field operations ----------
  add(type: FieldType, index?: number) {
    const label = PALETTE.find(p => p.type === type)?.label ?? type;
    const f = newField(type, label, this.fields());
    this.checkpoint();
    this.fields.update(list => {
      const copy = [...list];
      copy.splice(index ?? copy.length, 0, f);
      return copy;
    });
    this.selectedId.set(f.id);
    this.tab.set('display');
  }

  select(id: string) { this.selectedId.set(id); }

  remove(id: string) {
    this.checkpoint();
    this.fields.update(l => l.filter(f => f.id !== id));
    if (this.selectedId() === id) this.selectedId.set(null);
  }

  duplicate(id: string) {
    const src = this.fields().find(f => f.id === id);
    if (!src) return;
    const dup: FormField = { ...src, id: uid() };
    let n = src.name + 'Copy', i = 2;
    const taken = new Set(this.fields().map(f => f.name));
    while (taken.has(n)) n = src.name + 'Copy' + i++;
    dup.name = n;
    this.checkpoint();
    this.fields.update(l => { const c = [...l]; c.splice(l.findIndex(f => f.id === id) + 1, 0, dup); return c; });
    this.selectedId.set(dup.id);
  }

  move(id: string, delta: number) {
    const list = this.fields();
    const from = list.findIndex(f => f.id === id);
    const to = from + delta;
    if (from < 0 || to < 0 || to >= list.length) return;
    this.checkpoint();
    this.fields.update(l => { const c = [...l]; const [x] = c.splice(from, 1); c.splice(to, 0, x); return c; });
  }

  private reorder(id: string, toIndex: number) {
    const from = this.fields().findIndex(f => f.id === id);
    if (from < 0) return;
    let to = toIndex;
    if (from < to) to--;
    if (to === from) return;
    this.checkpoint();
    this.fields.update(l => { const c = [...l]; const [x] = c.splice(from, 1); c.splice(to, 0, x); return c; });
  }

  private patch<K extends keyof FormField>(key: K, value: FormField[K]) {
    const id = this.selectedId();
    if (!id) return;
    this.checkpoint(id + ':' + key);
    this.fields.update(l => l.map(f => (f.id === id ? { ...f, [key]: value } : f)));
  }

  onText(key: TextKey, e: Event) {
    const value = (e.target as HTMLInputElement).value;
    const cur = this.selected();
    // While the field name is still the auto-generated one, let it follow the label.
    if (key === 'label' && cur && toName(cur.label) === cur.name.replace(/\d+$/, '') ) {
      const base = toName(value);
      const taken = new Set(this.fields().filter(f => f.id !== cur.id).map(f => f.name));
      let n = base, i = 2;
      while (taken.has(n)) n = base + i++;
      this.patch('name', n);
    }
    this.patch(key, value);
  }
  onNum(key: NumKey, e: Event) {
    const v = (e.target as HTMLInputElement).value;
    this.patch(key, v === '' || isNaN(Number(v)) ? null : Number(v));
  }
  onRef(e: Event) {
    const v = (e.target as HTMLSelectElement).value;
    this.patch('refFormId', v ? Number(v) : null);
  }
  onBool(key: BoolKey, e: Event) { this.patch(key, (e.target as HTMLInputElement).checked); }
  onSelect(key: 'layout' | 'validation' | 'conditionField', e: Event) {
    const v = (e.target as HTMLSelectElement).value;
    if (key === 'layout') this.patch('layout', v as Layout);
    else if (key === 'validation') this.patch('validation', v as Validation);
    else this.patch('conditionField', v);
  }
  setName(e: Event) { this.name.set((e.target as HTMLInputElement).value); this.dirty.set(true); }
  setAttr(key: keyof FormAttributes, e: Event) {
    const v = (e.target as HTMLInputElement).value;
    this.attributes.update(a => ({ ...a, [key]: v }));
    this.dirty.set(true);
  }

  // ---------- drag and drop ----------
  dragNew(e: DragEvent, type: FieldType) {
    this.dragData = 'new:' + type;
    e.dataTransfer?.setData('text/plain', this.dragData);
    if (e.dataTransfer) e.dataTransfer.effectAllowed = 'copy';
    this.dragging.set(true);
  }

  dragMove(e: DragEvent, id: string) {
    this.dragData = 'move:' + id;
    e.dataTransfer?.setData('text/plain', this.dragData);
    if (e.dataTransfer) e.dataTransfer.effectAllowed = 'move';
    this.dragging.set(true);
  }

  dragEnd() { this.dragging.set(false); this.dropIndex.set(null); this.dragData = ''; }

  over(e: DragEvent) {
    if (!this.dragData) return;
    e.preventDefault();
    if (e.dataTransfer) e.dataTransfer.dropEffect = this.dragData.startsWith('new:') ? 'copy' : 'move';
    const items = Array.from((e.currentTarget as HTMLElement).querySelectorAll<HTMLElement>('.citem'));
    let idx = items.length;
    for (let i = 0; i < items.length; i++) {
      const r = items[i].getBoundingClientRect();
      if (e.clientY < r.top || (e.clientY <= r.bottom && e.clientX < r.left + r.width / 2)) { idx = i; break; }
    }
    this.dropIndex.set(idx);
  }

  leave(e: DragEvent) {
    const host = e.currentTarget as HTMLElement;
    if (!host.contains(e.relatedTarget as Node | null)) this.dropIndex.set(null);
  }

  drop(e: DragEvent) {
    e.preventDefault();
    const data = this.dragData || e.dataTransfer?.getData('text/plain') || '';
    const idx = this.dropIndex() ?? this.fields().length;
    if (data.startsWith('new:')) this.add(data.slice(4) as FieldType, idx);
    else if (data.startsWith('move:')) this.reorder(data.slice(5), idx);
    this.dragEnd();
  }

  // ---------- saving ----------
  private problems(): string {
    const names = new Set<string>();
    for (const f of this.fields()) {
      if (!/^[A-Za-z_][A-Za-z0-9_]*$/.test(f.name)) return `"${f.label}": field name "${f.name}" is not valid.`;
      if (names.has(f.name)) return `Two fields share the name "${f.name}".`;
      names.add(f.name);
      if (f.minLength != null && f.maxLength != null && f.minLength > f.maxLength) return `"${f.label}": min length is larger than max length.`;
      if (f.minRange != null && f.maxRange != null && f.minRange > f.maxRange) return `"${f.label}": min range is larger than max range.`;
      if (f.validation === 'custom' && f.pattern) {
        try { new RegExp(f.pattern); } catch { return `"${f.label}": the custom pattern is not a valid regular expression.`; }
      }
    }
    return '';
  }

  save(after?: () => void) {
    if (!this.name().trim()) { this.notify('Give the form a name first.', true); return; }
    const p = this.problems();
    if (p) { this.notify(p, true); return; }
    this.saving.set(true);
    this.api.updateForm(this.formId(), { name: this.name().trim(), attributes: this.attributes(), fields: this.fields() }).subscribe({
      next: f => {
        this.saving.set(false);
        this.dirty.set(false);
        this.form.set(f);
        this.notify('Form saved.');
        after?.();
      },
      error: e => { this.saving.set(false); this.notify(errorMessage(e), true); },
    });
  }

  publish() {
    if (this.dirty()) {
      this.save(() => this.publishSaved());
    } else {
      this.publishSaved();
    }
  }

  private publishSaved() {
    this.publishing.set(true);
    this.api.publishForm(this.formId()).subscribe({
      next: result => {
        this.publishing.set(false);
        this.isPublished.set(true);
        this.publishedUrl.set(result.publicUrl);
        this.embedCode.set(result.embedCode);
        this.showPublishPanel.set(true);
        this.notify('Form published successfully.');
      },
      error: e => { this.publishing.set(false); this.notify(errorMessage(e, 'Could not publish this form.'), true); },
    });
  }

  unpublish() {
    this.publishing.set(true);
    this.api.unpublishForm(this.formId()).subscribe({
      next: () => { this.publishing.set(false); this.isPublished.set(false); this.notify('Form unpublished. Its public URL is now disabled.'); },
      error: e => { this.publishing.set(false); this.notify(errorMessage(e, 'Could not unpublish this form.'), true); },
    });
  }

  copyText(value: string) {
    if (!value) return;
    navigator.clipboard.writeText(value).then(() => this.notify('Copied to clipboard.'))
      .catch(() => this.notify('Copy was blocked by the browser. Select and copy the text manually.', true));
  }

  private makeEmbedCode(url: string, title: string) {
    const safeTitle = title.replace(/&/g, '&amp;').replace(/"/g, '&quot;');
    return `<iframe src="${url}" width="100%" height="700" style="border:0;" title="${safeTitle}"></iframe>`;
  }

  preview() {
    const go = () => this.router.navigate(['/apps', this.appId(), 'forms', this.formId(), 'preview']);
    if (this.dirty()) this.save(go); else go();
  }

  private notify(text: string, error = false) {
    this.toast.set({ text, error });
    clearTimeout(this.toastTimer);
    this.toastTimer = setTimeout(() => this.toast.set(null), 3200);
  }
}

