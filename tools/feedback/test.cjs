// Local doubles only. Never contact a mailbox during tests.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const {randomUUID} = require('node:crypto');
const sent = [];
const props = new Map();
let now = Date.UTC(2026, 11, 20);
const api = {
  Date: {now: () => now},
  ContentService: {createTextOutput: text => text},
  LockService: {getScriptLock: () => ({tryLock: () => true, releaseLock() {}})},
  Session: {getEffectiveUser: () => ({getEmail: () => 'support@example.invalid'})},
  PropertiesService: {getScriptProperties: () => ({
    getProperty: key => props.get(key), setProperty: (key,value) => props.set(key,value)
  })},
  MailApp: {getRemainingDailyQuota: () => 10, sendEmail: msg => sent.push(msg)}
};
vm.runInNewContext(fs.readFileSync(__dirname + '/Feedback.gs', 'utf8'), api);
const post = payload => api.doPost({parameter: payload, postData: {length: 500}});
const item = {kind:'issue', id: randomUUID(), message:'Test mesajı', to:'elsewhere@example.invalid'};
for (const override of [{message:'  '},{message:'a'.repeat(1501)},{kind:'bad'},{id:'wrong'}])
  assert.equal(post({...item,...override}), 'INVALID');
assert.equal(post(item),'OK:' + item.id);
assert.equal(post(item),'OK:' + item.id);
assert.equal(sent.length,1);
assert.equal(sent[0].to,'support@example.invalid');
assert.equal(sent[0].body,item.message);
assert.equal(sent[0].subject, 'Gözet • Sorun bildirimi');
assert.ok(!props.get('recent').includes(item.message));
for (let i=0; i<4; i++) assert.match(post({...item,kind:'idea',id:randomUUID()}),/^OK:/);
assert.equal(post({...item,id:randomUUID()}),'BUSY');
assert.equal(sent.length,5);
assert.equal(sent[1].subject, 'Gözet • Öneri');
assert.equal(post(item), 'OK:' + item.id); // Duplicate receipt even when at the rate limit
now += 60001;
const next = {...item, id:randomUUID()};
const send = api.MailApp.sendEmail;
api.MailApp.sendEmail = () => { throw Error('mail unavailable'); };
assert.equal(post(next), 'UNAVAILABLE');
assert.equal(sent.length, 5);
api.MailApp.sendEmail = send;
api.MailApp.getRemainingDailyQuota = () => 0;
assert.equal(post(next), 'BUSY');
api.MailApp.getRemainingDailyQuota = () => 100;
assert.equal(post(next), 'OK:' + next.id);
assert.equal(sent.length, 6);
while (sent.length < 60) {
  now += 61000;
  assert.match(post({...item, id:randomUUID()}), /^OK:/);
}
assert.equal(post({...item, id:randomUUID()}), 'BUSY');
now += 86400001;
assert.match(post({...item, id:randomUUID()}), /^OK:/);
assert.equal(JSON.parse(props.get('recent')).length, 1);
console.log('Relay validation, recipient, subjects, deduplication, retries and quotas passed.');
