// Checks firestore.rules against the Firebase emulator: people reach their own data and nothing else.
// usage: node rules_test.mjs <projectId>   (the auth and firestore emulators must be running)
const project = process.argv[2], AUTH = 'http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts:signUp?key=test', DB = `http://127.0.0.1:8080/v1/projects/${project}/databases/(default)/documents`;
const person = async n => (await fetch(AUTH, { method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ email: `rules${n}_${Date.now()}@example.com`, password: 'fit-secret-1', returnSecureToken: true }) })).json();
const doc = o => ({ fields: Object.fromEntries(Object.entries(o).map(([k, v]) => [k, typeof v === 'number' ? { integerValue: String(v) } : { stringValue: v }])) });
const call = async (method, path, token, body) => (await fetch(`${DB}/${path}`, { method, headers: { 'content-type': 'application/json', ...(token ? { authorization: `Bearer ${token}` } : {}) }, body: body && JSON.stringify(doc(body)) })).status;
const [asha, ravi] = [await person(1), await person(2)], ok = { kind: 'profile', id: 'me', json: '{"name":"Asha"}', updatedAt: 5 }, mine = `users/${asha.localId}/docs/profile_me`;
const checks = [
  ['save my own profile', 200, 'PATCH', mine, asha.idToken, ok], ['read my own profile', 200, 'GET', mine, asha.idToken], ['list my own data', 200, 'GET', `users/${asha.localId}/docs`, asha.idToken],
  ['someone else reads it', 403, 'GET', mine, ravi.idToken], ['someone else lists it', 403, 'GET', `users/${asha.localId}/docs`, ravi.idToken], ['someone else changes it', 403, 'PATCH', mine, ravi.idToken, ok], ['someone else deletes it', 403, 'DELETE', mine, ravi.idToken],
  ['a stranger without an account reads it', 403, 'GET', mine], ['a stranger without an account writes it', 403, 'PATCH', mine, null, ok],
  ['an unknown kind', 403, 'PATCH', `users/${asha.localId}/docs/rank_me`, asha.idToken, { ...ok, kind: 'rank' }], ['extra fields', 403, 'PATCH', mine, asha.idToken, { ...ok, admin: 'yes' }], ['a wrong name', 403, 'PATCH', `users/${asha.localId}/docs/profile_other`, asha.idToken, ok], ['too much text', 403, 'PATCH', mine, asha.idToken, { ...ok, json: 'x'.repeat(60001) }],
  ['a place that is not allowed', 403, 'PATCH', `ranks/${asha.localId}`, asha.idToken, ok], ['delete my own profile', 200, 'DELETE', mine, asha.idToken]
];
let bad = 0; for (const [name, want, ...c] of checks) { const got = await call(...c); if (got !== want) bad++; console.log(got === want ? 'ok  ' : 'BAD ', name, got, got === want ? '' : `(expected ${want})`); }
console.log(`${checks.length} rule checks, ${bad} problems`); process.exit(bad ? 1 : 0);
