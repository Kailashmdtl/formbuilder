import { Component, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from '../api.service';

@Component({
  selector: 'app-shell',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  template: `
    <div class="shell">
      <aside class="sidebar">
        <div class="brand">
          <div class="brandmark">M</div>
          <strong>MDTL AppForge</strong>
          <small>Form builder</small>
        </div>
        <div class="nav-label">WORKSPACE</div>
        <a class="nav-link" routerLink="/apps" routerLinkActive="active">▦ Applications</a>
        <div class="userbox">
          @if (auth.user(); as u) {
            <b>{{ u.firstName }} {{ u.lastName }}</b>
            <span>{{ u.email }}</span>
          }
          <button type="button" (click)="auth.logout()">Sign out</button>
        </div>
      </aside>
      <main class="main"><router-outlet /></main>
    </div>`,
})
export class Shell {
  auth = inject(AuthService);
}
