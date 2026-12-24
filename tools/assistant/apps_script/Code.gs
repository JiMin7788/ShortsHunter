/**
 * ShortsHunter personal assistant — mail relay (Google Apps Script web app).
 * The phone POSTs {"token": "...", "subject": "...", "body": "..."}; this puts a message with that subject and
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
 * yet (an existing token is kept). Prints the token in the execution log.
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
  Logger.log('Messages go to: ' + Session.getEffectiveUser().getEmail());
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
    insertMessage(subject, body);
    return reply({ ok: true });
  } catch (err) {
    return reply({ ok: false, error: 'bad request' });
  }
}

function reply(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj)).setMimeType(ContentService.MimeType.JSON);
}

/** Inserts one message into the owner's mailbox. If the cached label was deleted, looks it up again once. */
function insertMessage(subject, body) {
  const raw = Utilities.base64EncodeWebSafe(rfc2822(subject, body), Utilities.Charset.UTF_8);
  try {
    Gmail.Users.Messages.insert({ raw: raw, labelIds: ['INBOX', 'UNREAD', labelId()] }, 'me');
  } catch (err) {
    PropertiesService.getScriptProperties().deleteProperty('LABEL_ID');
    Gmail.Users.Messages.insert({ raw: raw, labelIds: ['INBOX', 'UNREAD', labelId()] }, 'me');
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
function rfc2822(subject, body) {
  const me = Session.getEffectiveUser().getEmail();
  const encodedBody = Utilities.base64Encode(body, Utilities.Charset.UTF_8).replace(/(.{76})/g, '$1\r\n');
  return [
    'From: ' + me,
    'To: ' + me,
    'Subject: ' + encodeHeader(subject),
    'Date: ' + Utilities.formatDate(new Date(), 'GMT', "EEE, dd MMM yyyy HH:mm:ss '+0000'"),
    'Message-ID: <' + Utilities.getUuid() + '@shortshunter.assistant>',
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
