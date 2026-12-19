// Deploy privately from the support account, executing as the owner. The
// destination is fixed by that account and never read from an HTTP request.
function doPost(e) {
  const reply = value => ContentService.createTextOutput(value);
  const data = e && e.parameter;
  if (!data || !e.postData || e.postData.length > 16000 ||
      !['idea', 'issue'].includes(data.kind) ||
      !/^[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}$/.test(data.id) ||
      typeof data.message !== 'string' || !data.message.trim() || data.message.length > 1500) {
    return reply('INVALID');
  }
  const lock = LockService.getScriptLock();
  if (!lock.tryLock(3000)) return reply('BUSY');
  try {
    const store = PropertiesService.getScriptProperties();
    const now = Date.now();
    const recent = JSON.parse(store.getProperty('recent') || '[]')
      .filter(record => now - record.time < 86400000);
    if (recent.some(record => record.id === data.id)) return reply('OK:' + data.id);
    if (recent.length >= 60 || recent.filter(record => now - record.time < 60000).length >= 5 ||
        MailApp.getRemainingDailyQuota() < 1) return reply('BUSY');
    const recipient = Session.getEffectiveUser().getEmail();
    if (!recipient) return reply('UNAVAILABLE');
    MailApp.sendEmail({
      to: recipient,
      subject: data.kind === 'issue' ? 'Kesit • Sorun bildirimi' : 'Kesit • Öneri',
      body: data.message.trim()
    });
    recent.push({id: data.id, time: now});
    store.setProperty('recent', JSON.stringify(recent));
    return reply('OK:' + data.id);
  } catch (_) {
    return reply('UNAVAILABLE');
  } finally {
    lock.releaseLock();
  }
}
