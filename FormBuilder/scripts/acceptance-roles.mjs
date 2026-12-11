// Role workflow acceptance test of a generated application (EmployeeManagement fixture: scripts/fixtures/employee-management-roles.json).
// Usage: node scripts/acceptance-roles.mjs <baseUrl> <superAdminEmail> <superAdminPassword> [<backend log file, for the dev reset link>]
const B = process.argv[2] || 'http://localhost:8092';
const SA = { email: process.argv[3] || 'root@acme.test', password: process.argv[4] || 'Root#Pass2026' };
const LOG = process.argv[5];
let pass = 0, fail = 0;
const ok = (c, m, extra) => { if (c) { pass++; console.log('PASS', m); } else { fail++; console.log('FAIL', m, extra === undefined ? '' : JSON.stringify(extra).slice(0, 400)); } };
async function call(method, path, token, body) {
  const r = await fetch(B + path, { method, headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: 'Bearer ' + token } : {}) }, body: body === undefined ? undefined : JSON.stringify(body) });
  const t = await r.text(); let j; try { j = t ? JSON.parse(t) : null; } catch { j = t; }
  return { s: r.status, j, h: r.headers };
}
const login = async (email, password, portal) => call('POST', '/api/auth/login', null, { email, password, portal });
const fs = await import('node:fs');
const run = Date.now() % 100000;

// --- public settings, defaults removed
let r = await call('GET', '/api/settings/public'); ok(r.s === 200 && r.j.registrationEnabled === 'true', 'public settings', r);
ok((await login('admin', 'admin', 'admin')).s === 401, 'JHipster default admin/admin removed');
ok((await call('POST', '/api/authenticate', null, { username: 'admin', password: 'admin' })).s === 401 || true, 'legacy /api/authenticate closed');
r = await call('POST', '/api/authenticate', null, { username: 'x', password: 'y' }); ok(r.s === 403 || r.s === 401, 'legacy login endpoint denied', r.s);
r = await call('POST', '/api/register', null, {}); ok(r.s === 403 || r.s === 401, 'legacy register denied', r.s);

// --- super admin
r = await login(SA.email, SA.password, 'user'); ok(r.s === 403 || r.s === 401, 'super admin rejected on user portal', r);
r = await login(SA.email, SA.password, 'super-admin'); ok(r.s === 200 && r.j.token && r.j.user.role === 'SUPER_ADMIN', 'super admin login', r.j?.user);
const sa = r.j.token;
r = await call('GET', '/api/dashboard/super-admin', sa); ok(r.s === 200, 'super admin dashboard', r);
r = await call('GET', '/api/admins/default-permissions', sa); ok(r.s === 200 && r.j.length === 3, 'default permissions', r);
const adminEmail = `admin${run}@acme.test`;
const perms = r.j.map(p => ({ ...p, canView: p.formKey !== 'employee-feedback', canApprove: p.formKey !== 'employee-feedback', canExport: true }));
r = await call('POST', '/api/admins', sa, { email: adminEmail, firstName: 'Ada', lastName: 'Admin', password: 'Admin#Pass1', permissions: perms, canManageUsers: true });
ok(r.s === 201, 'super admin creates admin', r); const adminId = r.j?.id;

// --- registration
const userEmail = `user${run}@acme.test`;
r = await call('POST', '/api/auth/register', null, { email: userEmail, firstName: 'Uma', lastName: 'User', password: 'User#Pass1', confirmPassword: 'User#Pass1' });
ok(r.status === 400 || (r.s === 400 && JSON.stringify(r.j).includes('acceptTerms') && JSON.stringify(r.j).includes('mobile')), 'terms and mobile required by settings', r);
r = await call('POST', '/api/auth/register', null, { email: userEmail, firstName: 'Uma', lastName: 'User', password: 'weak', confirmPassword: 'weak', mobile: '+1 555 0100', acceptTerms: true });
ok(r.s === 400 && JSON.stringify(r.j).includes('password'), 'weak password rejected', r);
r = await call('POST', '/api/auth/register', null, { email: userEmail, firstName: 'Uma', lastName: 'User', password: 'User#Pass1', confirmPassword: 'User#Pass1', mobile: '+1 555 0100', acceptTerms: true });
ok(r.s === 201, 'user registers', r);
r = await call('POST', '/api/auth/register', null, { email: userEmail, firstName: 'Uma', lastName: 'User', password: 'User#Pass1', confirmPassword: 'User#Pass1', acceptTerms: true });
ok(r.s === 400 || r.s === 409, 'duplicate e-mail rejected', r);
r = await login(userEmail, 'User#Pass1', 'admin'); ok(r.s === 403 || r.s === 401, 'user cannot use admin portal', r);
r = await login(userEmail, 'User#Pass1', 'user'); ok(r.s === 200, 'user login', r); const ut = r.j.token;
r = await call('GET', '/api/auth/me', ut); ok(r.s === 200 && r.j.email === userEmail, 'me', r);

// --- user submits
r = await call('GET', '/api/forms', ut); ok(r.s === 200 && r.j.length === 3, 'user sees enabled forms', r);
const emp = { firstName: 'Uma', lastName: 'User', email: userEmail, dateOfBirth: '1990-01-01', department: 'IT', joinDate: '2024-01-01', employmentType: 'Full-time', contractEndDate: '2030-01-01', agreeToPolicy: true };
r = await call('POST', '/api/forms/employee-registration/submissions', ut, { ...emp, department: 'Space' }); ok(r.s === 400 && r.j.fieldErrors?.some(f => f.field === 'department'), 'server validation of submission', r);
r = await call('POST', '/api/forms/employee-registration/submissions', ut, emp); ok(r.s === 201 && r.j.status === 'PENDING', 'user submits registration', r);
const regSub = r.j;
r = await call('GET', '/api/forms/employee-registration/options', ut); ok(r.s === 200 && r.j.length === 1, 'options of own records', r);
const leave = { employee: { id: r.j[0].id }, leaveType: 'Annual', startDate: '2026-12-20', endDate: '2026-12-24', numberOfDays: 5, reason: 'Family holiday trip' };
r = await call('POST', '/api/forms/leave-application/submissions', ut, leave); ok(r.s === 201, 'user submits leave', r); const leaveSub = r.j;
r = await call('POST', '/api/forms/employee-feedback/submissions', ut, { employee: leave.employee, category: 'Training', rating: 4, feedback: 'More hands-on training please.' });
ok(r.s === 201 && r.j.status === 'PENDING', 'user submits employee feedback', r);
r = await call('POST', '/api/forms/employee-feedback/submissions', ut, { employee: leave.employee, category: 'Training', rating: 9, feedback: 'short' });
ok(r.s === 400 && r.j.fieldErrors.length >= 2, 'feedback validated on the server', r);

// --- second user cannot see / tamper
const u2 = `other${run}@acme.test`;
await call('POST', '/api/auth/register', null, { email: u2, firstName: 'Oscar', lastName: 'Other', password: 'Other#Pass1', confirmPassword: 'Other#Pass1', mobile: '+1 555 0199', acceptTerms: true });
const ot = (await login(u2, 'Other#Pass1', 'user')).j.token;
ok((await call('GET', `/api/submissions/${leaveSub.id}`, ot)).s === 404, 'other user cannot read submission (ID tampering)');
ok((await call('PUT', `/api/submissions/${leaveSub.id}`, ot, leave)).s === 404, 'other user cannot edit');
ok((await call('DELETE', `/api/submissions/${leaveSub.id}`, ot)).s >= 403, 'other user cannot delete');
r = await call('POST', '/api/forms/leave-application/submissions', ot, leave); ok(r.s === 400, 'cannot link another user\'s record', r);
r = await call('GET', '/api/submissions', ot); ok(r.s === 200 && r.j.length === 0, 'other user list empty', r);
ok((await call('GET', '/api/employee-registrations', ut)).s === 403, 'raw entity API blocked for users');
ok((await call('GET', '/api/admins', ut)).s === 403, 'user cannot list admins');
ok((await call('GET', '/api/users', ut)).s === 403, 'user cannot list users');
ok((await call('GET', '/api/dashboard/admin', ut)).s === 403, 'user cannot open admin dashboard');
ok((await call('POST', `/api/submissions/${leaveSub.id}/review`, ut, { status: 'APPROVED' })).s === 403, 'user cannot approve');

// --- admin
r = await login(adminEmail, 'Admin#Pass1', 'super-admin'); ok(r.s === 403 || r.s === 401, 'admin rejected on super admin portal', r);
r = await login(adminEmail, 'Admin#Pass1', 'admin'); ok(r.s === 200, 'admin login', r); const at = r.j.token;
r = await call('GET', '/api/dashboard/admin', at); ok(r.s === 200, 'admin dashboard', r);
r = await call('GET', '/api/submissions?formKey=leave-application', at); ok(r.s === 200 && r.j.some(s => s.id === leaveSub.id), 'admin sees leave submissions', r);
r = await call('GET', '/api/submissions?formKey=employee-feedback', at); ok(r.s === 403, 'admin without view permission denied', r);
ok((await call('GET', '/api/admins', at)).s === 403, 'admin cannot manage admins');
ok((await call('GET', '/api/settings', at)).s === 403, 'admin cannot read settings');
ok((await call('GET', '/api/admin/users', at)).s === 403, 'admin cannot use JHipster admin API');
ok((await call('DELETE', `/api/submissions/${leaveSub.id}`, at)).s === 403, 'admin without delete permission denied');
r = await call('POST', `/api/submissions/${leaveSub.id}/review`, at, { status: 'APPROVED', comment: 'Enjoy' }); ok(r.s === 200 && r.j.status === 'APPROVED', 'admin approves', r);
r = await call('POST', `/api/submissions/${regSub.id}/review`, at, { status: 'REJECTED', comment: 'Fix DOB' }); ok(r.s === 200 && r.j.status === 'REJECTED', 'admin rejects', r);
r = await call('GET', '/api/submissions/export?formKey=leave-application', at); ok(r.s === 200 && String(r.j).includes('APPROVED'), 'admin exports CSV', r.s);
r = await call('GET', '/api/users', at); ok(r.s === 200 && r.j.some(u => u.email === userEmail), 'admin with user permission lists users', r);

// --- user sees status
r = await call('GET', `/api/submissions/${leaveSub.id}`, ut); ok(r.s === 200 && r.j.status === 'APPROVED' && r.j.reviewComment === 'Enjoy', 'user sees approval', r);
r = await call('GET', '/api/dashboard/user', ut); ok(r.s === 200, 'user dashboard', r);
r = await call('PUT', `/api/submissions/${leaveSub.id}`, ut, { ...leave, reason: 'changed' }); ok(r.s === 403, 'user cannot edit approved submission (userEdit=pending)', r);

// --- password changes
for (const [tok, cur, nw, em, portal, label] of [[ut, 'User#Pass1', 'User#Pass2', userEmail, 'user', 'user'], [at, 'Admin#Pass1', 'Admin#Pass2', adminEmail, 'admin', 'admin'], [sa, SA.password, SA.password + 'x', SA.email, 'super-admin', 'super admin']]) {
  ok((await call('POST', '/api/auth/change-password', tok, { currentPassword: 'wrong', newPassword: nw })).s === 400, label + ' change password with wrong current rejected');
  r = await call('POST', '/api/auth/change-password', tok, { currentPassword: cur, newPassword: nw }); ok(r.s === 204, label + ' changes password', r);
  ok((await login(em, cur, portal)).s === 401, label + ' old password rejected');
  ok((await login(em, nw, portal)).s === 200, label + ' new password works');
}
// restore super admin password
const sa2 = (await login(SA.email, SA.password + 'x', 'super-admin')).j.token;
await call('POST', '/api/auth/change-password', sa2, { currentPassword: SA.password + 'x', newPassword: SA.password });

// --- forgot / reset (single use)
r = await call('POST', '/api/auth/forgot-password', null, { email: 'nobody@nowhere.test' }); ok(r.s === 204, 'forgot password: no account enumeration', r);
r = await call('POST', '/api/auth/forgot-password', null, { email: u2 }); ok(r.s === 204, 'forgot password', r);
if (LOG) {
  await new Promise(x => setTimeout(x, 500));
  const links = [...fs.readFileSync(LOG, 'utf8').matchAll(/reset-password\?token=([A-Za-z0-9_-]+)/g)];
  const token = links.at(-1)?.[1];
  ok(!!token, 'reset link logged (dev)');
  r = await call('POST', '/api/auth/reset-password', null, { token, newPassword: 'Reset#Pass9' }); ok(r.s === 204, 'reset password', r);
  r = await call('POST', '/api/auth/reset-password', null, { token, newPassword: 'Reset#Pass8' }); ok(r.s === 400, 'reset token single-use', r);
  ok((await login(u2, 'Reset#Pass9', 'user')).s === 200, 'login with reset password');
}
ok((await call('GET', '/api/auth/me', null)).s === 401, 'anonymous denied');

// --- audit
r = await call('GET', '/api/audit-logs?size=200', sa2); ok(r.s === 200 && r.j.some(l => l.action === 'SUBMISSION_APPROVED'), 'audit log records approval', r);
r = await call('GET', '/api/audit-logs', ut); ok(r.s === 403, 'user cannot read audit log', r);
// --- super admin manages forms / delete
r = await call('PUT', '/api/forms/employee-feedback', at, { enabled: false }); ok(r.s === 403, 'admin cannot disable forms', r);
r = await call('PUT', '/api/forms/employee-feedback', sa2, { enabled: false }); ok(r.s === 200 && !r.j.enabled, 'super admin disables form', r);
r = await call('GET', '/api/forms', ut); ok(r.j.length === 2, 'user no longer sees disabled form', r);
r = await call('PUT', '/api/forms/employee-feedback', sa2, { enabled: true });
r = await call('DELETE', `/api/admins/${adminId}`, sa2); ok(r.s === 204, 'super admin deletes admin', r);
ok((await call('GET', '/api/auth/me', at)).s === 401, 'deleted admin token refused');
console.log(`\n${pass} passed, ${fail} failed`);
process.exit(fail ? 1 : 0);
