const B = 'http://localhost:8092/api';
let T = '';
async function call(m, p, b) {
  const r = await fetch(B + p, { method: m, headers: { 'Content-Type': 'application/json', ...(T ? { Authorization: 'Bearer ' + T } : {}) }, body: b === undefined ? undefined : JSON.stringify(b) });
  const t = await r.text(); let j; try { j = JSON.parse(t); } catch { j = t; }
  return { status: r.status, body: j, headers: r.headers };
}
const ok = (c, m) => { console.log((c ? 'PASS ' : 'FAIL ') + m); if (!c) process.exitCode = 1; };
let r = await call('GET', '/employee-registrations'); ok(r.status === 401, 'APIs require authentication');
r = await call('POST', '/authenticate', { username: 'admin', password: 'admin' }); T = r.body.id_token; ok(!!T, 'login admin/admin');
r = await call('GET', '/employee-registrations'); ok(r.status === 200 && r.body.length === 0, 'no faker sample data');
const emp = { firstName: 'Jane', lastName: 'Doe', email: 'jane@example.com', phone: '+1 555 123 4567', dateOfBirth: '1990-02-03', department: 'IT', joinDate: '2026-01-05',
  employmentType: 'Full-time', address: '1 Main St', photo: Buffer.from('hello').toString('base64'), photoContentType: 'text/plain', agreeToPolicy: true };
r = await call('POST', '/employee-registrations', emp); ok(r.status === 201, 'Employee Registration persisted'); const empId = r.body.id;
r = await call('POST', '/employee-registrations', { ...emp, firstName: 'J1', email: 'bad', department: 'Sales' });
const fe = (r.body.fieldErrors ?? []).map(x => x.field).sort();
ok(r.status === 400 && ['department', 'email', 'firstName'].every(f => fe.includes(f)), 'Employee validation errors: ' + fe.join(','));
r = await call('POST', '/employee-registrations', { ...emp, joinDate: null }); ok(r.status === 400, 'required field enforced');
r = await call('POST', '/employee-registrations', { ...emp, employmentType: 'Contract', contractEndDate: '2026-12-31' }); ok(r.status === 201, 'conditional field stored');
r = await call('POST', '/leave-applications', { employee: { id: empId }, leaveType: 'Sick', startDate: '2026-03-01', endDate: '2026-03-02', numberOfDays: 1.5, reason: 'Flu and fever', urgent: true });
ok(r.status === 201, 'Leave Application persisted with employee link'); const leaveId = r.body.id;
r = await call('POST', '/leave-applications', { employee: { id: empId }, leaveType: 'Sick', startDate: '2026-03-01', endDate: '2026-03-02', numberOfDays: 99, reason: 'short' });
ok(r.status === 400, 'Leave range/length validation (' + (r.body.fieldErrors ?? []).map(x => x.field).join(',') + ')');
r = await call('POST', '/leave-applications', { leaveType: 'Sick', startDate: '2026-03-01', endDate: '2026-03-02', numberOfDays: 1, reason: 'No employee given' });
ok(r.status === 400, 'required relationship enforced');
r = await call('POST', '/salary-details', { employee: { id: empId }, baseSalary: 75000.5, bonus: 1000, currency: 'EUR', effectiveFrom: '2026-01-01', bankAccount: 'DE89370400440532', paymentMode: 'Bank transfer' });
ok(r.status === 201, 'Salary Details persisted');
r = await call('POST', '/salary-details', { employee: { id: 999999 }, baseSalary: 1, currency: 'EUR', effectiveFrom: '2026-01-01', bankAccount: 'DE89370400440532' });
ok(r.status >= 400, 'foreign key to missing employee rejected (' + r.status + ')');
r = await call('POST', '/salary-details', { employee: { id: empId }, baseSalary: -5, currency: 'XXX', effectiveFrom: '2026-01-01', bankAccount: 'short' });
ok(r.status === 400, 'Salary validation (' + (r.body.fieldErrors ?? []).map(x => x.field).join(',') + ')');
r = await call('GET', `/leave-applications/${leaveId}`); ok(r.body.employee?.id === empId, 'read back leave with employee');
r = await call('GET', '/employee-registrations?page=0&size=1'); ok(r.headers.get('x-total-count') === '2' && r.body.length === 1, 'pagination + X-Total-Count');
r = await call('PUT', `/leave-applications/${leaveId}`, { id: leaveId, employee: { id: empId }, leaveType: 'Annual', startDate: '2026-03-01', endDate: '2026-03-05', numberOfDays: 5, reason: 'Family holiday' });
ok(r.status === 200 && r.body.leaveType === 'Annual', 'update');
r = await call('DELETE', `/leave-applications/${leaveId}`); ok(r.status === 204, 'delete');
r = await call('GET', `/employee-registrations/${empId}`); ok(Buffer.from(r.body.photo, 'base64').toString() === 'hello', 'file (blob) persisted');
