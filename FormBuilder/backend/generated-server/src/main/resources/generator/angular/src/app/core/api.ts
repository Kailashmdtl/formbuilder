import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { map } from 'rxjs';

export type Status = 'PENDING' | 'APPROVED' | 'REJECTED';
export interface Owner {
  id: number;
  email: string;
  firstName: string | null;
  lastName: string | null;
}
export interface FieldInfo {
  name: string;
  label: string;
  type: string;
  refForm: string | null;
}
export interface HistoryItem {
  actor: string;
  action: string;
  status: string | null;
  comment: string | null;
  at: string;
}
export interface SubmissionView {
  id: number;
  formKey: string;
  formName: string;
  recordId: number;
  status: Status;
  reviewComment: string | null;
  reviewedBy: string | null;
  reviewedAt: string | null;
  createdAt: string;
  updatedAt: string;
  owner: Owner;
  data: Record<string, unknown>;
  fields: FieldInfo[];
  permissions: { canEdit: boolean; canApprove: boolean; canDelete: boolean };
  history: HistoryItem[];
}
export interface SubmissionSummary {
  id: number;
  formKey: string;
  formName: string;
  status: Status;
  owner: Owner;
  createdAt: string;
  updatedAt: string;
  preview: Record<string, string>;
}
export interface FormInfo {
  formKey: string;
  name: string;
  description: string | null;
  enabled: boolean;
}
export interface FormStat {
  formKey: string;
  name: string;
  enabled: boolean;
  total: number;
  pending: number;
  approved: number;
  rejected: number;
}
export interface Totals {
  total: number;
  pending: number;
  approved: number;
  rejected: number;
}
export interface Dashboard {
  totals: Totals;
  forms: FormStat[];
  recent: SubmissionSummary[];
  totalForms?: number;
  totalUsers?: number;
  totalAdmins?: number;
  permissions?: { formKey: string; canEdit: boolean; canApprove: boolean; canDelete: boolean; canExport: boolean }[] | null;
  recentActivity?: AuditEntry[];
}
export interface FormPermission {
  formKey: string;
  canView: boolean;
  canEdit: boolean;
  canApprove: boolean;
  canDelete: boolean;
  canExport: boolean;
}
export interface AdminView {
  id: number;
  email: string;
  firstName: string | null;
  lastName: string | null;
  activated: boolean;
  canManageUsers: boolean;
  permissions: FormPermission[];
  submissionsInScope: number;
  reviewsDone: number;
  createdBy: string | null;
  createdAt: string | null;
}
export interface AdminRequest {
  email?: string;
  firstName: string;
  lastName: string;
  password?: string;
  activated?: boolean;
  canManageUsers: boolean;
  permissions: FormPermission[];
}
export interface UserView {
  id: number;
  email: string;
  firstName: string | null;
  lastName: string | null;
  mobile: string | null;
  activated: boolean;
  submissions: number;
  createdAt: string | null;
}
export interface AuditEntry {
  id: number;
  actor: string;
  action: string;
  entityType: string | null;
  entityId: string | null;
  details: string | null;
  createdAt: string;
}
export interface Page<T> {
  rows: T[];
  total: number;
}

function params(o: Record<string, string | number | null | undefined>) {
  let p = new HttpParams();
  for (const [k, v] of Object.entries(o)) if (v !== null && v !== undefined && v !== '') p = p.set(k, String(v));
  return p;
}

/** Client of the generated application's REST API. All access rules are enforced by the server. */
@Injectable({ providedIn: 'root' })
export class Api {
  private http = inject(HttpClient);

  private page<T>(url: string, q: Record<string, string | number | null | undefined>) {
    return this.http
      .get<T[]>(url, { params: params(q), observe: 'response' })
      .pipe(map(r => ({ rows: r.body ?? [], total: Number(r.headers.get('X-Total-Count') ?? r.body?.length ?? 0) }) as Page<T>));
  }

  forms() {
    return this.http.get<FormInfo[]>('/api/forms');
  }
  setFormEnabled(key: string, enabled: boolean) {
    return this.http.put<FormInfo>(`/api/forms/${key}`, { enabled });
  }

  submissions(q: { formKey?: string; status?: string; q?: string; ownerId?: number; page?: number; size?: number; sort?: string }) {
    return this.page<SubmissionSummary>('/api/submissions', q);
  }
  submission(id: number | string) {
    return this.http.get<SubmissionView>(`/api/submissions/${id}`);
  }
  review(id: number, status: 'APPROVED' | 'REJECTED' | 'PENDING', comment: string) {
    return this.http.post<SubmissionView>(`/api/submissions/${id}/review`, { status, comment });
  }
  deleteSubmission(id: number) {
    return this.http.delete<void>(`/api/submissions/${id}`);
  }
  exportCsv(formKey: string) {
    return this.http.get(`/api/submissions/export`, { params: params({ formKey }), responseType: 'blob' });
  }

  dashboard(kind: 'user' | 'admin' | 'super-admin') {
    return this.http.get<Dashboard>(`/api/dashboard/${kind}`);
  }

  users(q: string, page: number, size = 20) {
    return this.page<UserView>('/api/users', { q, page, size });
  }
  updateUser(id: number, body: Partial<UserView>) {
    return this.http.put<UserView>(`/api/users/${id}`, body);
  }
  deleteUser(id: number) {
    return this.http.delete<void>(`/api/users/${id}`);
  }

  admins() {
    return this.http.get<AdminView[]>('/api/admins');
  }
  defaultPermissions() {
    return this.http.get<FormPermission[]>('/api/admins/default-permissions');
  }
  createAdmin(body: AdminRequest) {
    return this.http.post<AdminView>('/api/admins', body);
  }
  updateAdmin(id: number, body: AdminRequest) {
    return this.http.put<AdminView>(`/api/admins/${id}`, body);
  }
  deleteAdmin(id: number) {
    return this.http.delete<void>(`/api/admins/${id}`);
  }
  resetAdminPassword(id: number) {
    return this.http.post<void>(`/api/admins/${id}/reset-password`, {});
  }

  auditLogs(q: { actor?: string; action?: string; entityType?: string; page?: number; size?: number }) {
    return this.page<AuditEntry>('/api/audit-logs', q);
  }
  settings() {
    return this.http.get<Record<string, string>>('/api/settings');
  }
  saveSettings(body: Record<string, string>) {
    return this.http.put<Record<string, string>>('/api/settings', body);
  }
}

/** Saves a blob as a file download. */
export function download(blob: Blob, name: string) {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = name;
  a.click();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
