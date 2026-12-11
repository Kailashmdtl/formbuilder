import fs from 'node:fs';
const [,, fixture, outZip] = process.argv;
const B = 'http://localhost:8080/api';
let T = '';
async function call(method, path, body, raw) {
  const r = await fetch(B + path, { method, headers: { 'Content-Type': 'application/json', ...(T ? { Authorization: 'Bearer ' + T } : {}) }, body: body === undefined ? undefined : (typeof body === 'string' ? body : JSON.stringify(body)) });
  if (raw) return r;
  const t = await r.text(); let j; try { j = JSON.parse(t); } catch { j = t; }
  return { status: r.status, body: j };
}
const ok = (c, m) => { console.log((c ? 'PASS ' : 'FAIL ') + m); if (!c) process.exitCode = 1; };
const email = `e2e${Date.now()}@example.com`;
let r = await call('POST', '/auth/signup', { firstName: 'E2E', lastName: 'Tester', email, password: 'secret123' });
ok(r.status === 200, 'signup'); T = r.body.token;
r = await call('POST', '/applications', { name: 'EmployeeManagement', description: 'Employees, leave and feedback' });
ok(r.status === 201 || r.status === 200, 'create application'); const appId = r.body.id;
const forms = JSON.parse(fs.readFileSync(fixture, 'utf8'));
const ids = [];
for (const f of forms) {
  const fields = JSON.parse(JSON.stringify(f.fields).replaceAll('"@0"', String(ids[0] ?? 0)));
  r = await call('POST', `/applications/${appId}/forms`, { name: f.name, attributes: f.attributes, fields });
  ok(r.status === 200, 'create form ' + f.name + (r.status === 200 ? '' : ' ' + JSON.stringify(r.body))); ids.push(r.body.id);
}
r = await call('GET', `/applications/${appId}/spec`);
ok(r.body.valid && r.body.spec.forms.length === 3, 'application JSON valid with 3 forms ' + JSON.stringify(r.body.errors));
r = await call('GET', `/applications/${appId}/jdl`);
ok(r.status === 200 && r.body.includes('LeaveApplication{employee(firstName) required} to EmployeeRegistration'), 'JDL');
r = await call('GET', `/applications/${appId}/schema-mssql.sql`);
ok(r.status === 200 && r.body.includes('CREATE TABLE [leave_application]'), 'SQL schema');
r = await call('POST', '/generator/validate', '{"specVersion":"1.0","application":{"name":"x"},"forms":[]}');
ok(r.body.valid === false && r.body.errors.length > 0, 'validate rejects bad JSON');
r = await call('GET', '/form-definitions');
ok(r.status === 403, 'non-admin blocked from /api/form-definitions (' + r.status + ')');
// authentication and user management settings of the generated app
r = await call('GET', `/applications/${appId}/auth-config`);
ok(r.status === 200 && r.body.values.registrationEnabled === 'true' && r.body.choices.userEdit.length === 3, 'auth settings defaults');
r = await call('PUT', `/applications/${appId}/auth-config`, { ...r.body.values, passwordMinLength: '2' });
ok(r.status === 400 && r.body.errors.some(e => e.startsWith('passwordMinLength')), 'invalid auth setting rejected');
r = await call('PUT', `/applications/${appId}/auth-config`, { mobileField: 'required', termsRequired: 'true', passwordMinLength: '10', userEdit: 'pending' });
ok(r.status === 200 && r.body.values.mobileField === 'required' && r.body.values.approvalWorkflow === 'true', 'auth settings saved');
r = await call('GET', `/applications/${appId}/spec`);
ok(r.body.spec.auth.passwordMinLength === '10' && r.body.spec.auth.termsRequired === 'true', 'auth settings in application JSON');
// publish + public submission
r = await call('POST', `/forms/${ids[0]}/publish`, {}); const pub = r.body.publicId;
const saveT = T; T = '';
r = await call('POST', `/public/forms/${pub}/submissions`, { firstName: 'J1', email: 'bad' });
ok(r.status === 400 && r.body.fieldErrors.firstName && r.body.fieldErrors.email, 'public submission validated server-side');
r = await call('POST', `/public/forms/${pub}/submissions`, { firstName: 'Jane', lastName: 'Doe', email: 'jane@example.com', dateOfBirth: '1990-02-03', department: 'IT', joinDate: '2026-01-01', employmentType: 'Full-time', agreeToPolicy: true });
ok(r.status === 201, 'public submission stored');
T = saveT;
r = await call('GET', `/forms/${ids[0]}/submissions`);
ok(r.body.total === 1, 'submission listed for owner');
// another user cannot see it
const other = await call('POST', '/auth/signup', { firstName: 'O', lastName: 'U', email: 'o' + email, password: 'secret123' });
const mine = T; T = other.body.token;
r = await call('GET', `/applications/${appId}/spec`); ok(r.status === 404, 'other user cannot read spec');
r = await call('POST', `/applications/${appId}/generations`, {}); ok(r.status === 404, 'other user cannot generate');
T = mine;
// generate
r = await call('POST', `/applications/${appId}/generations`, { verifyBuild: true });
ok(r.status === 202, 'generation started'); const job = r.body.id;
r = await call('POST', `/applications/${appId}/generations`, {}); ok(r.status === 429, 'second concurrent job refused (' + r.status + ')');
let j; const t0 = Date.now();
do { await new Promise(s => setTimeout(s, 5000)); j = (await call('GET', `/generations/${job}`)).body; console.log('  ...', j.status, j.step); } while (['QUEUED', 'RUNNING'].includes(j.status));
console.log(`  took ${Math.round((Date.now() - t0) / 1000)}s`);
if (j.status !== 'SUCCEEDED' && j.log) { console.log(j.log.split('\n').slice(-60).join('\n')); }
ok(j.status === 'SUCCEEDED', 'generation succeeded ' + (j.error ?? ''));
const z = await call('GET', `/generations/${job}/download`, undefined, true);
ok(z.status === 200, 'zip download');
fs.writeFileSync(outZip, Buffer.from(await z.arrayBuffer()));
T = other.body.token; r = await call('GET', `/generations/${job}/download`, undefined, true); ok(r.status === 404, 'other user cannot download');
