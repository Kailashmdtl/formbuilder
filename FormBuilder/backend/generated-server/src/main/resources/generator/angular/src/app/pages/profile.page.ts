import { DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { AuthService, Me, serverErrors } from '../core/auth';

@Component({
  selector: 'app-profile',
  imports: [FormsModule, DatePipe],
  template: ` <div class="page-head">
      <div>
        <h1>My profile</h1>
        <p class="sub">{{ auth.me()?.email }} · member since {{ auth.me()?.createdAt | date: 'mediumDate' }}</p>
      </div>
    </div>
    <form class="card" style="max-width:560px" (ngSubmit)="save()">
      @if (error()) {
        <div class="notice error" role="alert">{{ error() }}</div>
      }
      @if (saved()) {
        <div class="notice success" role="status">Profile saved.</div>
      }
      <div class="fields">
        <div class="half">
          <label class="field-label" for="fn">First name</label><input id="fn" class="field" name="firstName" [(ngModel)]="m.firstName" />
          @if (fe()['firstName']) {
            <div class="err">{{ fe()['firstName'] }}</div>
          }
        </div>
        <div class="half">
          <label class="field-label" for="ln">Last name</label><input id="ln" class="field" name="lastName" [(ngModel)]="m.lastName" />
          @if (fe()['lastName']) {
            <div class="err">{{ fe()['lastName'] }}</div>
          }
        </div>
        <div>
          <label class="field-label" for="mo">Mobile</label><input id="mo" class="field" type="tel" name="mobile" [(ngModel)]="m.mobile" />
          @if (fe()['mobile']) {
            <div class="err">{{ fe()['mobile'] }}</div>
          }
        </div>
      </div>
      <div class="actions" style="margin-top:16px"><button class="btn primary" type="submit" [disabled]="busy()">Save</button></div>
    </form>`,
})
export class ProfilePage {
  auth = inject(AuthService);
  private http = inject(HttpClient);
  m = { firstName: this.auth.me()?.firstName ?? '', lastName: this.auth.me()?.lastName ?? '', mobile: this.auth.me()?.mobile ?? '' };
  busy = signal(false);
  saved = signal(false);
  error = signal('');
  fe = signal<Record<string, string>>({});

  save() {
    this.busy.set(true);
    this.saved.set(false);
    this.error.set('');
    this.http.put<Me>('/api/auth/profile', this.m).subscribe({
      next: me => {
        this.busy.set(false);
        this.auth.me.set(me);
        this.saved.set(true);
        this.fe.set({});
      },
      error: e => {
        this.busy.set(false);
        const s = serverErrors(e);
        this.error.set(s.message);
        this.fe.set(s.fields);
      },
    });
  }
}
