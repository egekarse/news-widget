// Local doubles only. Never contact a mailbox during tests.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const {randomUUID} = require('node:crypto');
const sent = [];
const props = new Map();
const api = {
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
assert.ok(!props.get('recent').includes(item.message));
for (let i=0; i<4; i++) assert.match(post({...item,kind:'idea',id:randomUUID()}),/^OK:/);
assert.equal(post({...item,id:randomUUID()}),'BUSY');
assert.equal(sent.length,5);
console.log('Relay validation, fixed recipient, deduplication and throttling passed.');
