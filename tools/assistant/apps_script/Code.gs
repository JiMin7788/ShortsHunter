/**
 * ShortsHunter personal assistant — mail relay (Google Apps Script web app).
 * The phone POSTs {"token", "id", "receivedAt" (epoch ms), "subject", "body"}; this puts a message with that subject and
 * body straight into the mailbox of the account that owns the script (Gmail API messages.insert: nothing is
 * "sent", so the daily send limit does not apply). Labels: INBOX, UNREAD and LABEL_NAME.
 * Deployment steps: docs/personal/ASSISTANT_SETUP.md
 *
 * Needs the advanced Gmail service: editor → Services (+) → Gmail API → Add (identifier "Gmail").
 * The token lives in Script Properties (key TOKEN), not in this file. Run setup() once to create it.
 */

const LABEL_NAME = '폰알림';

/**
 * Run from the editor: asks for the Gmail permission, creates the label, and creates the token if there is none
 * yet (an existing token is kept). Prints the token in the execution log and puts one test message in the inbox,
 * so a missing Gmail service or permission shows up here as an error.
 */
function setup() {
  const props = PropertiesService.getScriptProperties();
  let token = props.getProperty('TOKEN');
  if (!token) {
    token = Utilities.getUuid() + Utilities.getUuid();
    props.setProperty('TOKEN', token);
  }
  props.deleteProperty('LABEL_ID');
  Logger.log('Label "' + LABEL_NAME + '" id: ' + labelId());
  Logger.log('TOKEN (paste into the phone app): ' + token);
  insertMessage('[ShortsHunter] setup', 'Apps Script setup works.', new Date(), Utilities.getUuid());
  Logger.log('Test message inserted for: ' + Session.getEffectiveUser().getEmail());
}

/** Run from the editor to replace the token (then paste the new one into the phone app). */
function resetToken() {
  PropertiesService.getScriptProperties().deleteProperty('TOKEN');
  setup();
}

function doPost(e) {
  try {
    const expected = PropertiesService.getScriptProperties().getProperty('TOKEN');
    const data = JSON.parse(e.postData.contents);
    if (!expected || typeof data.token !== 'string' || data.token !== expected) {
      return reply({ ok: false, error: 'unauthorized' });
    }
    const subject = String(data.subject || '').replace(/[\r\n]+/g, ' ').slice(0, 200);
    const body = String(data.body || '').slice(0, 10000);
    if (!subject) return reply({ ok: false, error: 'empty subject' });
    const id = String(data.id || '').replace(/[^A-Za-z0-9-]/g, '').slice(0, 64) || Utilities.getUuid();
    insertOnce(subject, body, mailDate(data.receivedAt), id);
    return reply({ ok: true });
  } catch (err) {
    return reply({ ok: false, error: 'bad request' });
  }
}

function reply(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj)).setMimeType(ContentService.MimeType.JSON);
}

/** The phone's notification time; the current time when missing or implausible (older than 2 days, in the future). */
function mailDate(receivedAt) {
  const now = Date.now();
  const ok = typeof receivedAt === 'number' && receivedAt > now - 48 * 3600 * 1000 && receivedAt <= now;
  return new Date(ok ? receivedAt : now);
}

/** Skips an id already inserted in the last 6 hours: the phone retries when an answer got lost on the way. */
function insertOnce(subject, body, date, id) {
  const cache = CacheService.getScriptCache();
  const lock = LockService.getScriptLock();
  lock.tryLock(20000); // on timeout go on without it: a rare duplicate is better than a lost message
  try {
    if (cache.get(id)) return;
    insertMessage(subject, body, date, id);
    cache.put(id, '1', 21600);
  } finally {
    lock.releaseLock();
  }
}

/** Inserts one message into the owner's mailbox. If the cached label was deleted, looks it up again once. */
function insertMessage(subject, body, date, id) {
  const raw = Utilities.base64EncodeWebSafe(rfc2822(subject, body, date, id), Utilities.Charset.UTF_8);
  const insert = function () {
    // dateHeader: Gmail sorts and searches by the Date header instead of the insertion time.
    Gmail.Users.Messages.insert(
      { raw: raw, labelIds: ['INBOX', 'UNREAD', labelId()] }, 'me', null, { internalDateSource: 'dateHeader' });
  };
  try {
    insert();
  } catch (err) {
    PropertiesService.getScriptProperties().deleteProperty('LABEL_ID');
    insert();
  }
}

/** Id of the LABEL_NAME label (created when missing); cached in Script Properties. */
function labelId() {
  const props = PropertiesService.getScriptProperties();
  let id = props.getProperty('LABEL_ID');
  if (id) return id;
  const found = (Gmail.Users.Labels.list('me').labels || []).filter(function (l) { return l.name === LABEL_NAME; })[0];
  id = found ? found.id : Gmail.Users.Labels.create(
    { name: LABEL_NAME, labelListVisibility: 'labelShow', messageListVisibility: 'show' }, 'me').id;
  props.setProperty('LABEL_ID', id);
  return id;
}

/** Raw RFC 2822 message from and to the owner: UTF-8 subject (RFC 2047), base64 UTF-8 plain-text body. */
function rfc2822(subject, body, date, id) {
  const me = Session.getEffectiveUser().getEmail();
  const encodedBody = Utilities.base64Encode(body, Utilities.Charset.UTF_8).replace(/(.{76})/g, '$1\r\n');
  return [
    'From: ' + me,
    'To: ' + me,
    'Subject: ' + encodeHeader(subject),
    'Date: ' + Utilities.formatDate(date, 'GMT', "EEE, dd MMM yyyy HH:mm:ss '+0000'"),
    'Message-ID: <' + id + '@shortshunter.assistant>',
    'MIME-Version: 1.0',
    'Content-Type: text/plain; charset=UTF-8',
    'Content-Transfer-Encoding: base64',
    '',
    encodedBody,
  ].join('\r\n');
}

/** RFC 2047 encoded words, 10 characters each (≤ 75 chars per word, never splitting a character), folded. */
function encodeHeader(text) {
  const chars = Array.from(text);
  const words = [];
  for (let i = 0; i < chars.length; i += 10) {
    const part = chars.slice(i, i + 10).join('');
    words.push('=?UTF-8?B?' + Utilities.base64Encode(part, Utilities.Charset.UTF_8) + '?=');
  }
  return words.join('\r\n ');
}
