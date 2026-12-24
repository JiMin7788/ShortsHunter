/**
 * ShortsHunter personal assistant — mail relay (Google Apps Script web app).
 * The phone POSTs {"token": "...", "subject": "...", "body": "..."}; this sends it to the account that owns the
 * script. Deployment steps: docs/personal/ASSISTANT_SETUP.md
 *
 * The token lives in Script Properties (key TOKEN), not in this file. Run setup() once to create it.
 */

/** Run once from the editor: creates a random token, stores it and prints it in the execution log. */
function setup() {
  const token = Utilities.getUuid() + Utilities.getUuid();
  PropertiesService.getScriptProperties().setProperty('TOKEN', token);
  // Touch Gmail so this first run asks for the mail permission as well.
  GmailApp.getAliases();
  Logger.log('TOKEN (paste into the phone app): ' + token);
  Logger.log('Mails go to: ' + Session.getEffectiveUser().getEmail());
}

function doPost(e) {
  try {
    const expected = PropertiesService.getScriptProperties().getProperty('TOKEN');
    const data = JSON.parse(e.postData.contents);
    if (!expected || typeof data.token !== 'string' || data.token !== expected) {
      return reply({ ok: false, error: 'unauthorized' });
    }
    const subject = String(data.subject || '').slice(0, 200);
    const body = String(data.body || '').slice(0, 10000);
    if (!subject) return reply({ ok: false, error: 'empty subject' });
    GmailApp.sendEmail(Session.getEffectiveUser().getEmail(), subject, body);
    return reply({ ok: true });
  } catch (err) {
    return reply({ ok: false, error: 'bad request' });
  }
}

function reply(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj)).setMimeType(ContentService.MimeType.JSON);
}
