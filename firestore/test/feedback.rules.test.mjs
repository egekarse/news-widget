// Run: npx firebase emulators:exec --only firestore --project demo-gozet "node firestore/test/feedback.rules.test.mjs"
import { readFileSync } from 'node:fs';
import assert from 'node:assert/strict';
import { initializeTestEnvironment, assertSucceeds, assertFails } from '@firebase/rules-unit-testing';
import { doc, setDoc, getDoc, deleteDoc, serverTimestamp } from 'firebase/firestore';

const env = await initializeTestEnvironment({
  projectId: 'demo-gozet',
  firestore: { rules: readFileSync(new URL('../firestore.rules', import.meta.url), 'utf8') },
});
const db = env.unauthenticatedContext().firestore();
const id = '0b8f3a3e-6f1d-4c2a-9d7e-2f4b1c9a7e10';
const ref = doc(db, 'feedback', id);
const msg = { k: 'issue', m: 'Bildirim gelmedi', at: serverTimestamp() };
const results = [];
async function check(name, fn) { await fn(); results.push('ok  ' + name); }

await check('first send creates', () => assertSucceeds(setDoc(ref, msg)));
await check('second create of the same id is refused', () => assertFails(setDoc(ref, msg)));
await check('same kind and text to the same id is accepted (lost answer)', () =>
  assertSucceeds(setDoc(ref, { k: 'issue', m: 'Bildirim gelmedi' }, { merge: true })));
await check('other text under the same id is refused', () =>
  assertFails(setDoc(ref, { k: 'issue', m: 'Başka metin' }, { merge: true })));
await check('other kind under the same id is refused', () =>
  assertFails(setDoc(ref, { k: 'idea', m: 'Bildirim gelmedi' }, { merge: true })));
await check('changing the time is refused', () =>
  assertFails(setDoc(ref, { at: serverTimestamp() }, { merge: true })));
await check('adding a field is refused', () =>
  assertFails(setDoc(ref, { x: 1 }, { merge: true })));
await check('reading stays closed', () => assertFails(getDoc(ref)));
await check('deleting stays closed', () => assertFails(deleteDoc(ref)));
const other = doc(db, 'feedback', '1c9e2b4a-7d3f-4e5a-8b6c-0d1e2f3a4b5c');
await check('a confirm for a message that never arrived is refused', () =>
  assertFails(setDoc(other, { k: 'issue', m: 'Bildirim gelmedi' }, { merge: true })));
await env.withSecurityRulesDisabled(async c => {
  const s = (await getDoc(doc(c.firestore(), 'feedback', id))).data();
  assert.equal(s.m, 'Bildirim gelmedi'); assert.equal(s.k, 'issue');
  results.push('ok  stored message unchanged after the repeats');
});
await env.cleanup();
console.log(results.join('\n'));
