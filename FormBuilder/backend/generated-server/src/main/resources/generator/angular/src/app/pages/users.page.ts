import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Api, UserView } from '../core/api';
import { AuthService, serverErrors } from '../core/auth';
import { UI, personName } from '../core/ui';

/** Registered users. Administrators with the "manage users" right may edit and deactivate; only the Super Admin deletes. */
@Component({
  selector: 'app-users',
  imports: [FormsModule, UI],
  template: ` <div class="page-head">
      <div>
        <h1>Users</h1>
        <p class="sub">{{ total() }} registered user(s)</p>
      </div>
    </div>
    @if (error()) {
      <div class="notice error" role="alert">{{ error() }}</div>
    }
    @if (message()) {
      <div class="notice success" role="status">{{ message() }}</div>
    }
    <div class="filters">
      <input class="field" type="search" placeholder="Name or e-mail" [(ngModel)]="q" (keyup.enter)="load(0)" aria-label="Search users" />
      <button class="btn" type="button" (click)="load(0)">Search</button>
    </div>
    <div class="card" style="overflow:auto">
      <table class="table">
        <thead>
          <tr>
            <th>Name</th>
            <th>E-mail</th>
            <th>Mobile</th>
            <th>Status</th>
            <th>Submissions</th>
            <th>Registered</th>
            <th></th>
          </tr>
        </thead>
        <tbody>
          @for (u of rows(); track u.id) {
            <tr>
              <td>{{ name(u) }}</td>
              <td>{{ u.email }}</td>
              <td>{{ u.mobile }}</td>
              <td>
                @if (u.activated) {
                  <span class="badge approved">Active</span>
                } @else {
                  <span class="badge rejected">Inactive</span>
                }
              </td>
              <td>{{ u.submissions }}</td>
              <td>{{ u.createdAt | date: 'mediumDate' }}</td>
              <td>
                <div class="actions" style="justify-content:flex-end">
                  <button class="btn small" type="button" (click)="edit(u)">Edit</button>
                  <button class="btn small" type="button" (click)="toggle(u)">{{ u.activated ? 'Deactivate' : 'Activate' }}</button>
                  @if (auth.isSuperAdmin()) {
                    <button class="btn small danger" type="button" (click)="toDelete.set(u)">Delete</button>
                  }
                </div>
              </td>
            </tr>
          } @empty {
            <tr>
              <td colspan="7" class="sub">No users found.</td>
            </tr>
          }
        </tbody>
      </table>
      <app-pager [page]="page()" [total]="total()" (go)="load($event)" />
    </div>
    @if (editing(); as e) {
      <app-dialog title="Edit user" (closed)="editing.set(null)">
        @if (formError()) {
          <div class="notice error" role="alert">{{ formError() }}</div>
        }
        <div class="fields">
          <div class="half">
            <label class="field-label" for="ufn">First name</label><input id="ufn" class="field" [(ngModel)]="e.firstName" />
          </div>
          <div class="half">
            <label class="field-label" for="uln">Last name</label><input id="uln" class="field" [(ngModel)]="e.lastName" />
          </div>
          <div><label class="field-label" for="umo">Mobile</label><input id="umo" class="field" [(ngModel)]="e.mobile" /></div>
        </div>
        <div class="actions" style="margin-top:14px">
          <button class="btn primary" type="button" (click)="save(e)">Save</button
          ><button class="btn" type="button" (click)="editing.set(null)">Cancel</button>
        </div>
      </app-dialog>
    }
    @if (toDelete(); as u) {
      <app-dialog title="Delete user" (closed)="toDelete.set(null)">
        <p>Delete {{ u.email }}? Users with submissions cannot be deleted; deactivate them instead.</p>
        <div class="actions">
          <button class="btn danger" type="button" (click)="remove(u)">Delete</button
          ><button class="btn" type="button" (click)="toDelete.set(null)">Cancel</button>
        </div>
      </app-dialog>
    }`,
})
export class UsersPage {
  auth = inject(AuthService);
  private api = inject(Api);
  rows = signal<UserView[]>([]);
  total = signal(0);
  page = signal(0);
  error = signal('');
  formError = signal('');
  message = signal('');
  editing = signal<UserView | null>(null);
  toDelete = signal<UserView | null>(null);
  q = '';
  name = (u: UserView) => personName(u);

  constructor() {
    this.load(0);
  }

  load(page: number) {
    this.page.set(page);
    this.api.users(this.q, page).subscribe({
      next: r => {
        this.rows.set(r.rows);
        this.total.set(r.total);
      },
      error: e => this.error.set(serverErrors(e).message),
    });
  }

  edit(u: UserView) {
    this.formError.set('');
    this.editing.set({ ...u });
  }

  save(u: UserView) {
    this.api.updateUser(u.id, { firstName: u.firstName, lastName: u.lastName, mobile: u.mobile }).subscribe({
      next: () => {
        this.editing.set(null);
        this.message.set('User saved.');
        this.load(this.page());
      },
      error: e => this.formError.set(serverErrors(e).message),
    });
  }

  toggle(u: UserView) {
    this.api.updateUser(u.id, { activated: !u.activated }).subscribe({
      next: () => {
        this.message.set(`${u.email} ${u.activated ? 'deactivated' : 'activated'}.`);
        this.load(this.page());
      },
      error: e => this.error.set(serverErrors(e).message),
    });
  }

  remove(u: UserView) {
    this.api.deleteUser(u.id).subscribe({
      next: () => {
        this.toDelete.set(null);
        this.message.set(`Deleted ${u.email}.`);
        this.load(this.page());
      },
      error: e => {
        this.toDelete.set(null);
        this.error.set(serverErrors(e).message);
      },
    });
  }
}
