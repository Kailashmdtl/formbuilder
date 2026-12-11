import { DatePipe } from '@angular/common';
import { Component, DestroyRef, computed, effect, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Api, GenerationJob, errorMessage } from '../api.service';
import { Application } from '../models';
import { AuthSettings } from './auth-settings';

type View = 'json' | 'jdl' | 'sql' | 'validate';

@Component({
  selector: 'app-generate',
  imports: [RouterLink, DatePipe, AuthSettings],
  styles: [`
    .cols { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); gap: 16px; align-items: start; }
    @media (max-width: 1100px) { .cols { grid-template-columns: 1fr; } }
    .tabs { display: flex; gap: 6px; margin-bottom: 10px; flex-wrap: wrap; }
    .tabs button { border: 1px solid var(--line); background: #fff; border-radius: 8px; padding: 6px 12px; font-weight: 600; }
    .tabs button.on { background: var(--navy); color: #fff; border-color: var(--navy); }
    .code { max-height: 520px; overflow: auto; }
    .log { max-height: 420px; overflow: auto; font-size: 12px; white-space: pre-wrap; }
    .status { display: inline-block; padding: 2px 8px; border-radius: 99px; font-size: 12px; font-weight: 700; }
    .status.SUCCEEDED { background: #e7f6f1; color: var(--green); }
    .status.FAILED { background: #fdecea; color: var(--red); }
    .status.RUNNING, .status.QUEUED { background: #eef3ff; color: var(--blue); }
    textarea.json { width: 100%; min-height: 360px; font: 12px ui-monospace, monospace; }
    ul.errors { margin: 6px 0 0; padding-left: 18px; }
  `],
  template: `
    <div class="page-head">
      <div>
        <div class="crumbs"><a routerLink="/apps">Applications</a> / <a [routerLink]="['/apps', appId()]">{{ app()?.name }}</a> / Generate</div>
        <h1>Generate full-stack application</h1>
        <p class="sub">All forms of this application become one Spring Boot backend, one Angular frontend and one SQL Server database.</p>
      </div>
      <a class="btn" [routerLink]="['/apps', appId()]">← Back to forms</a>
    </div>

    @if (error()) { <div class="notice error" role="alert">{{ error() }}</div> }

    <div class="cols">
      <section class="card">
        <h2>1. Application definition</h2>
        @if (specErrors().length) {
          <div class="notice error" role="alert"><b>Fix these problems before generating:</b>
            <ul class="errors">@for (e of specErrors(); track e) { <li>{{ e }}</li> }</ul></div>
        } @else if (specLoaded()) {
          <div class="notice success">The application JSON is valid ({{ formCount() }} form(s)).</div>
        }
        <div class="tabs" role="tablist">
          <button type="button" role="tab" [class.on]="view() === 'json'" [attr.aria-selected]="view() === 'json'" (click)="show('json')">Application JSON</button>
          <button type="button" role="tab" [class.on]="view() === 'jdl'" [attr.aria-selected]="view() === 'jdl'" (click)="show('jdl')">JDL</button>
          <button type="button" role="tab" [class.on]="view() === 'sql'" [attr.aria-selected]="view() === 'sql'" (click)="show('sql')">SQL Server schema</button>
          <button type="button" role="tab" [class.on]="view() === 'validate'" [attr.aria-selected]="view() === 'validate'" (click)="show('validate')">Validate JSON</button>
        </div>
        @switch (view()) {
          @case ('json') { <pre class="code">{{ specJson() || 'Loading…' }}</pre> }
          @case ('jdl') { <pre class="code">{{ jdl() || (specErrors().length ? 'Fix the problems above to see the JDL.' : 'Loading…') }}</pre> }
          @case ('sql') { <pre class="code">{{ sql() || (specErrors().length ? 'Fix the problems above to see the schema.' : 'Loading…') }}</pre> }
          @case ('validate') {
            <p class="sub mini">Paste or edit an application JSON to check it and convert it to JDL. This does not change your forms.</p>
            <label class="field-label" for="vjson">Application JSON</label>
            <textarea id="vjson" class="field json" [value]="draft()" (input)="draft.set($any($event.target).value)"></textarea>
            <div class="actions" style="margin-top:8px"><button class="btn" type="button" (click)="validateDraft()">Validate and convert</button></div>
            @if (draftResult(); as r) {
              @if (r.valid) { <div class="notice success" style="margin-top:10px">Valid.</div><pre class="code">{{ r.jdl }}</pre> }
              @else { <div class="notice error" style="margin-top:10px"><ul class="errors">@for (e of r.errors; track e) { <li>{{ e }}</li> }</ul></div> }
            }
          }
        }
      </section>

      <app-auth-settings [appId]="appId()" (saved)="loadSpec()" />

      <section class="card">
        <h2>3. Generate and download</h2>
        <label class="inline"><input type="checkbox" [checked]="verify()" (change)="verify.set($any($event.target).checked)">
          Verify that the generated backend compiles and the frontend builds (takes several minutes)</label>
        <div class="actions" style="margin:12px 0">
          <button class="btn primary" type="button" (click)="generate()" [disabled]="starting() || running() || specErrors().length > 0">
            {{ running() ? 'Generating…' : starting() ? 'Starting…' : 'Generate project' }}</button>
        </div>

        @if (current(); as j) {
          <div class="row-between"><b>Run {{ j.createdAt | date: 'medium' }}</b><span class="status {{ j.status }}">{{ j.status }}</span></div>
          <p class="sub mini" aria-live="polite">{{ j.step }}</p>
          @if (j.error) { <div class="notice error" role="alert">{{ j.error }}</div> }
          @if (j.status === 'SUCCEEDED') {
            <div class="actions" style="margin-bottom:10px">
              <button class="btn primary" type="button" (click)="download(j)" [disabled]="downloading()">⇩ Download ZIP ({{ kb(j.zipSize) }})</button>
            </div>
          }
          <details [open]="j.status !== 'SUCCEEDED'">
            <summary>Generation log</summary>
            <pre class="code log">{{ j.log || 'Waiting for output…' }}</pre>
          </details>
        }

        @if (history().length) {
          <h3 style="margin-top:18px">Previous runs</h3>
          <table class="table">
            <thead><tr><th>Started</th><th>Status</th><th>Build check</th><th></th></tr></thead>
            <tbody>
              @for (h of history(); track h.id) {
                <tr>
                  <td class="muted">{{ h.createdAt | date: 'short' }}</td>
                  <td><span class="status {{ h.status }}">{{ h.status }}</span></td>
                  <td>{{ h.verifyBuild ? 'Yes' : 'No' }}</td>
                  <td><div class="actions" style="justify-content:flex-end">
                    <button class="btn small" type="button" (click)="open(h.id)">Details</button>
                    @if (h.status === 'SUCCEEDED') { <button class="btn small" type="button" (click)="download(h)">ZIP</button> }
                    @if (h.status === 'SUCCEEDED' || h.status === 'FAILED') { <button class="btn small danger" type="button" (click)="remove(h)">Delete</button> }
                  </div></td>
                </tr>
              }
            </tbody>
          </table>
        }
      </section>
    </div>`,
})
export class GeneratePage {
  private api = inject(Api);
  appId = input.required<string>();

  app = signal<Application | null>(null);
  error = signal('');
  view = signal<View>('json');
  specJson = signal('');
  specErrors = signal<string[]>([]);
  specLoaded = signal(false);
  formCount = signal(0);
  jdl = signal('');
  sql = signal('');
  draft = signal('');
  draftResult = signal<{ valid: boolean; errors: string[]; jdl: string | null } | null>(null);
  verify = signal(false);
  starting = signal(false);
  downloading = signal(false);
  current = signal<GenerationJob | null>(null);
  history = signal<GenerationJob[]>([]);
  running = computed(() => ['QUEUED', 'RUNNING'].includes(this.current()?.status ?? ''));
  private timer: ReturnType<typeof setInterval> | undefined;

  constructor() {
    inject(DestroyRef).onDestroy(() => this.stopPolling());
    effect(() => {
      const id = this.appId();
      this.api.application(id).subscribe({ next: a => this.app.set(a), error: e => this.error.set(errorMessage(e)) });
      this.loadSpec();
      this.loadHistory(true);
    });
  }

  loadSpec() {
    this.api.spec(this.appId()).subscribe({
      next: r => {
        const json = JSON.stringify(r.spec, null, 2);
        this.specJson.set(json);
        this.draft.set(json);
        this.specErrors.set(r.errors);
        this.formCount.set((r.spec as { forms?: unknown[] })?.forms?.length ?? 0);
        this.specLoaded.set(true);
        if (r.valid) {
          this.api.jdl(this.appId()).subscribe({ next: t => this.jdl.set(t), error: e => this.error.set(errorMessage(e)) });
          this.api.schemaSql(this.appId()).subscribe({ next: t => this.sql.set(t), error: e => this.error.set(errorMessage(e)) });
        }
      },
      error: e => this.error.set(errorMessage(e, 'Could not build the application JSON.')),
    });
  }

  private loadHistory(resumeRunning = false) {
    this.api.generations(this.appId()).subscribe({
      next: list => {
        this.history.set(list);
        if (resumeRunning) {
          const active = list.find(j => j.status === 'QUEUED' || j.status === 'RUNNING');
          if (active) this.open(active.id);
        }
      },
      error: e => this.error.set(errorMessage(e)),
    });
  }

  show(v: View) { this.view.set(v); }

  validateDraft() {
    this.api.validateSpec(this.draft()).subscribe({
      next: r => this.draftResult.set(r),
      error: e => this.draftResult.set({ valid: false, errors: [errorMessage(e, 'The JSON could not be validated.')], jdl: null }),
    });
  }

  generate() {
    this.error.set('');
    this.starting.set(true);
    this.api.startGeneration(this.appId(), this.verify()).subscribe({
      next: j => { this.starting.set(false); this.current.set(j); this.poll(j.id); this.loadHistory(); },
      error: e => { this.starting.set(false); this.error.set(errorMessage(e, 'Could not start the generation.')); },
    });
  }

  open(id: string) {
    this.stopPolling();
    this.api.generation(id).subscribe({
      next: j => { this.current.set(j); if (j.status === 'QUEUED' || j.status === 'RUNNING') this.poll(id); },
      error: e => this.error.set(errorMessage(e)),
    });
  }

  private poll(id: string) {
    this.stopPolling();
    this.timer = setInterval(() => {
      this.api.generation(id).subscribe({
        next: j => {
          this.current.set(j);
          if (j.status === 'SUCCEEDED' || j.status === 'FAILED') { this.stopPolling(); this.loadHistory(); }
        },
        error: e => { this.stopPolling(); this.error.set(errorMessage(e)); },
      });
    }, 2000);
  }

  private stopPolling() {
    if (this.timer) clearInterval(this.timer);
    this.timer = undefined;
  }

  download(j: GenerationJob) {
    this.downloading.set(true);
    this.api.downloadGeneration(j.id).subscribe({
      next: res => {
        this.downloading.set(false);
        const name = /filename="?([^";]+)"?/.exec(res.headers.get('Content-Disposition') ?? '')?.[1] ?? 'project.zip';
        const url = URL.createObjectURL(res.body!);
        const a = document.createElement('a');
        a.href = url;
        a.download = name;
        a.click();
        setTimeout(() => URL.revokeObjectURL(url), 10000);
      },
      error: e => { this.downloading.set(false); this.error.set(errorMessage(e, 'Download failed.')); },
    });
  }

  remove(j: GenerationJob) {
    if (!confirm('Delete this generation and its ZIP?')) return;
    this.api.deleteGeneration(j.id).subscribe({
      next: () => { if (this.current()?.id === j.id) this.current.set(null); this.loadHistory(); },
      error: e => this.error.set(errorMessage(e)),
    });
  }

  kb(n: number | null) { return n == null ? '' : n > 1048576 ? (n / 1048576).toFixed(1) + ' MB' : Math.round(n / 1024) + ' KB'; }
}
