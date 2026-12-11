import { Component, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from '../core/auth';
import { FORMS } from '../forms';

/** Navigation for the signed-in role: users fill in forms; administrators review; the Super Admin manages everything. */
@Component({
  selector: 'app-shell',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  template: ` <div class="shell">
    <aside class="sidebar">
      <div class="brand">
        <strong>{{ APP_TITLE }}</strong>
      </div>
      @switch (auth.role()) {
        @case ('USER') {
          <a class="nav-link" routerLink="/" [routerLinkActiveOptions]="{ exact: true }" routerLinkActive="active">Dashboard</a>
          <a class="nav-link" routerLink="/submissions" routerLinkActive="active">My submissions</a>
          <div class="nav-section">Forms</div>
          @for (f of forms; track f.key) {
            <a class="nav-link" [routerLink]="'/forms/' + f.key" routerLinkActive="active">{{ f.name }}</a>
          }
        }
        @case ('ADMIN') {
          <a class="nav-link" routerLink="/admin" routerLinkActive="active">Dashboard</a>
          <a class="nav-link" routerLink="/submissions" routerLinkActive="active">Submissions</a>
          <a class="nav-link" routerLink="/users" routerLinkActive="active">Users</a>
          <a class="nav-link" routerLink="/audit" routerLinkActive="active">My activity</a>
        }
        @case ('SUPER_ADMIN') {
          <a class="nav-link" routerLink="/super-admin" [routerLinkActiveOptions]="{ exact: true }" routerLinkActive="active">Dashboard</a>
          <a class="nav-link" routerLink="/admin" routerLinkActive="active">Review dashboard</a>
          <a class="nav-link" routerLink="/submissions" routerLinkActive="active">Submissions</a>
          <div class="nav-section">Administration</div>
          <a class="nav-link" routerLink="/super-admin/admins" routerLinkActive="active">Administrators</a>
          <a class="nav-link" routerLink="/users" routerLinkActive="active">Users</a>
          <a class="nav-link" routerLink="/super-admin/forms" routerLinkActive="active">Forms</a>
          <a class="nav-link" routerLink="/audit" routerLinkActive="active">Audit log</a>
          <a class="nav-link" routerLink="/super-admin/settings" routerLinkActive="active">Settings</a>
        }
      }
      <div class="nav-section">Account</div>
      <a class="nav-link" routerLink="/profile" routerLinkActive="active">Profile</a>
      <a class="nav-link" routerLink="/change-password" routerLinkActive="active">Change password</a>
      <div class="userbox">
        @if (auth.me(); as m) {
          <b>{{ m.firstName }} {{ m.lastName }}</b
          ><span class="sub" style="font-size:12px">{{ m.email }}</span
          ><br />
          <span class="role-tag">{{ roleName[m.role] }}</span>
        }
        <button type="button" (click)="auth.logout()">Sign out</button>
      </div>
    </aside>
    <main class="main"><router-outlet /></main>
  </div>`,
})
export class Shell {
  auth = inject(AuthService);
  forms = FORMS;
  roleName: Record<string, string> = { USER: 'User', ADMIN: 'Administrator', SUPER_ADMIN: 'Super Admin' };
}
