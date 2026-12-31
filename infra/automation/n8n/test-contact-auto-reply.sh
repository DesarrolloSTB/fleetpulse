#!/bin/sh
set -eu

DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
FLOW="$DIR/contact-auto-reply.json"
START="$DIR/start.sh"

run_unit() {
  node - "$FLOW" "$START" <<'NODE'
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { execFileSync } = require('node:child_process');

const [flowPath, startPath] = process.argv.slice(2);
const flow = JSON.parse(fs.readFileSync(flowPath, 'utf8'));

assert.equal(flow.id, 'ftw258-contact-auto-reply');
const imap = flow.nodes.find((n) => n.type === 'n8n-nodes-base.emailReadImap');
assert.equal(imap.parameters.postProcessAction, 'nothing');

const ensure = flow.nodes.find((n) => n.name === 'Ensure reply table');
assert.equal(ensure.executeOnce, true);
assert.equal(ensure.alwaysOutputData, true);

const claim = flow.nodes.find((n) => n.name === 'Claim 24h reply slot');
assert.equal(claim.executeOnce, true);
assert.match(claim.parameters.query, /^WITH\s+batch\s+AS\s*\(/i);
assert.match(claim.parameters.query, /DISTINCT\s+ON\s*\(\s*sender\s*\)/i);
assert.match(claim.parameters.query, /jsonb_to_recordset\(\$1::jsonb\)/i);
assert.match(claim.parameters.query, /ON CONFLICT \(sender\) DO UPDATE/i);
assert.match(claim.parameters.query, /24 hours/i);
assert.match(claim.parameters.query, /\)\s*SELECT\s+c\.sender,\s*b\.subject\s+FROM\s+claimed\s+c/is);
assert.match(claim.parameters.options.queryReplacement, /JSON\.stringify\(\$\('Filter automatic messages'\)\.all\(\)/);

const reply = flow.nodes.find((n) => n.type === 'n8n-nodes-base.emailSend');
assert.equal(reply.parameters.toEmail, '={{ $json.sender }}');
assert.equal(reply.parameters.subject, '={{ $json.subject }}');
assert.equal(reply.parameters.text, 'We received your message. We will contact you soon.');
assert.equal(reply.parameters.options.appendAttribution, false);

const filterNode = flow.nodes.find((n) => n.name === 'Filter automatic messages');
const runFilterWithOwn = (own, items) => {
  const code = filterNode.parameters.jsCode.replace(
    'const ownAddresses = [];',
    `const ownAddresses = ${JSON.stringify(own)};`,
  );
  return new Function('$input', code)({ all: () => items.map((json) => ({ json })) });
};
const own = ['hello@fleetpulse.systems', 'reply@fleetpulse.systems', 'alerts@fleetpulse.systems'];

// 1. Normal messages in a batch using real parseRawEmail full-line headers (including folded Auto-Submitted: no)
const normal = runFilterWithOwn(own, [
  {
    from: { value: [{ address: 'Ana@Example.com' }] },
    subject: 'Need GPS quote',
    headers: { 'return-path': 'Return-Path: <ana@example.com>' },
  },
  {
    from: { text: 'Luis <luis@example.com>' },
    subject: 'Re: Follow-up',
    headers: { 'auto-submitted': 'Auto-Submitted: no', 'return-path': 'Return-Path: <luis@example.com>' },
  },
  {
    from: { value: [{ address: 'folded@example.com' }] },
    subject: 'Folded header',
    headers: { 'auto-submitted': 'Auto-Submitted:\r\n no' },
  },
  {
    from: { value: [{ address: 'no-subject@example.com' }] },
    headers: {},
  },
]);
assert.deepEqual(
  normal.map((i) => i.json),
  [
    { sender: 'ana@example.com', replySubject: 'Re: Need GPS quote' },
    { sender: 'luis@example.com', replySubject: 'Re: Follow-up' },
    { sender: 'folded@example.com', replySubject: 'Re: Folded header' },
    { sender: 'no-subject@example.com', replySubject: 'We received your message' },
  ],
);

// 2. Automatic messages, newsletters, delivery errors (full header lines), and all own addresses must be ignored
const ignored = runFilterWithOwn(own, [
  { from: { value: [{ address: 'a@example.com' }] }, subject: 'OOO', headers: { 'auto-submitted': 'Auto-Submitted: auto-replied' } },
  { from: { value: [{ address: 'b@example.com' }] }, subject: 'Gen', headers: { 'auto-submitted': 'Auto-Submitted:\r\n auto-generated' } },
  { from: { value: [{ address: 'c@example.com' }] }, subject: 'Bulk', headers: { precedence: 'Precedence: bulk' } },
  { from: { value: [{ address: 'd@example.com' }] }, subject: 'Junk', headers: { precedence: 'Precedence:\r\n JUNK' } },
  { from: { value: [{ address: 'e@example.com' }] }, subject: 'List', headers: { precedence: 'Precedence: list' } },
  { from: { value: [{ address: 'f@example.com' }] }, subject: 'News', headers: { 'list-id': 'List-Id: <news.example.com>' } },
  { from: { value: [{ address: 'g@example.com' }] }, subject: 'Bounce 1', headers: { 'return-path': 'Return-Path: <>' } },
  { from: { value: [{ address: 'h@example.com' }] }, subject: 'Bounce 2', headers: { 'return-path': 'Return-Path:' } },
  { from: { value: [{ address: 'i@example.com' }] }, subject: 'Bounce 3', headers: { 'return-path': 'Return-Path:\r\n <>' } },
  { from: { value: [{ address: 'MAILER-DAEMON@mx.example.com' }] }, subject: 'Undelivered', headers: { 'return-path': 'Return-Path: <>' } },
  { from: { value: [{ address: 'no-reply@example.com' }] }, subject: 'Notice', headers: {} },
  { from: { value: [{ address: 'noreply@example.com' }] }, subject: 'Notice 2', headers: {} },
  { from: { value: [{ address: 'Hello@FleetPulse.Systems' }] }, subject: 'Self user', headers: {} },
  { from: { value: [{ address: 'REPLY@FleetPulse.Systems' }] }, subject: 'Self replyFrom', headers: {} },
  { from: { value: [{ address: 'Alerts@FleetPulse.Systems' }] }, subject: 'Self alertFrom', headers: {} },
  { from: { value: [{ address: '' }] }, subject: 'Empty sender', headers: {} },
]);
assert.equal(ignored.length, 0);

// 3. start.sh node block stays off without mailbox settings, and wires credentials/flow when configured
const startSrc = fs.readFileSync(startPath, 'utf8');
const match = startSrc.match(/node <<'NODE'\r?\n([\s\S]*?)\r?\nNODE/);
assert.ok(match, 'start.sh node block not found');
const script = match[1]
  .replace("'/opt/fleetpulse/n8n/workflow.json'", JSON.stringify(path.join(path.dirname(flowPath), 'workflow.json')))
  .replace("'/opt/fleetpulse/n8n/contact-auto-reply.json'", JSON.stringify(flowPath));

const tmpOff = fs.mkdtempSync(path.join(os.tmpdir(), 'ftw258-off-'));
const tmpOn = fs.mkdtempSync(path.join(os.tmpdir(), 'ftw258-on-'));
try {
  execFileSync(process.execPath, ['-e', script], {
    env: {
      WORK: tmpOff,
      SMTP_HOST: 'mailpit', SMTP_PORT: '1025', SMTP_USER: '', SMTP_PASSWORD: '',
      N8N_WEBHOOK_SECRET: 'secret', ALERT_EMAIL_FROM: 'alerts@fleetpulse.local', ALERT_EMAIL_TO: 'ops@fleetpulse.local',
      CONTACT_IMAP_HOST: '', CONTACT_IMAP_USER: '', CONTACT_IMAP_PASSWORD: '',
    },
  });
  assert.equal(fs.existsSync(path.join(tmpOff, 'contact-auto-reply.json')), false);
  const credsOff = JSON.parse(fs.readFileSync(path.join(tmpOff, 'credentials.json'), 'utf8'));
  assert.deepEqual(credsOff.map((c) => c.id), ['ftw66-smtp', 'ftw66-hmac']);

  execFileSync(process.execPath, ['-e', script], {
    env: {
      WORK: tmpOn,
      SMTP_HOST: 'mailpit', SMTP_PORT: '1025', SMTP_USER: '', SMTP_PASSWORD: '',
      N8N_WEBHOOK_SECRET: 'secret', ALERT_EMAIL_FROM: 'alerts@fleetpulse.local', ALERT_EMAIL_TO: 'ops@fleetpulse.local',
      DB_POSTGRESDB_HOST: 'postgres', DB_POSTGRESDB_PORT: '5432', DB_POSTGRESDB_DATABASE: 'n8n',
      DB_POSTGRESDB_USER: 'fleetpulse', DB_POSTGRESDB_PASSWORD: 'pw',
      CONTACT_IMAP_HOST: 'imap.local', CONTACT_IMAP_PORT: '1143', CONTACT_IMAP_USER: 'hello@fleetpulse.local',
      CONTACT_IMAP_PASSWORD: 'pw', CONTACT_REPLY_FROM: 'FleetPulse <reply@fleetpulse.local>',
    },
  });
  assert.equal(fs.existsSync(path.join(tmpOn, 'contact-auto-reply.json')), true);
  const credsOn = JSON.parse(fs.readFileSync(path.join(tmpOn, 'credentials.json'), 'utf8'));
  assert.deepEqual(credsOn.map((c) => c.id), ['ftw66-smtp', 'ftw66-hmac', 'ftw258-imap', 'ftw258-postgres']);
  const imapCred = credsOn.find((c) => c.id === 'ftw258-imap');
  assert.equal(imapCred.data.secure, false);
  const rendered = JSON.parse(fs.readFileSync(path.join(tmpOn, 'contact-auto-reply.json'), 'utf8'));
  assert.equal(
    rendered.nodes.find((n) => n.type === 'n8n-nodes-base.emailSend').parameters.fromEmail,
    'FleetPulse <reply@fleetpulse.local>',
  );
  const renderedFilter = rendered.nodes.find((n) => n.name === 'Filter automatic messages').parameters.jsCode;
  assert.match(renderedFilter, /hello@fleetpulse\.local/);
  assert.match(renderedFilter, /reply@fleetpulse\.local/);
  assert.match(renderedFilter, /alerts@fleetpulse\.local/);
} finally {
  fs.rmSync(tmpOff, { recursive: true, force: true });
  fs.rmSync(tmpOn, { recursive: true, force: true });
}

console.log('FTW-258 unit checks passed: JSON valid, 20 message filter cases passed, batch/SELECT assertions passed, start.sh gating passed.');
NODE
}

if [ "${1:-}" = "--unit" ]; then
  run_unit
  exit 0
fi

run_unit

mailpit=${MAILPIT_API:-http://127.0.0.1:8025/api/v1/messages}
smtp_host=${CONTACT_TEST_SMTP_HOST:-127.0.0.1}
smtp_port=${CONTACT_TEST_SMTP_PORT:-3025}
imap_host=${CONTACT_TEST_IMAP_HOST:-127.0.0.1}
imap_port=${CONTACT_TEST_IMAP_PORT:-3143}
imap_user=${CONTACT_IMAP_USER:?Set CONTACT_IMAP_USER for local IMAP integration test}
imap_pass=${CONTACT_IMAP_PASSWORD:?Set CONTACT_IMAP_PASSWORD for local IMAP integration test}
compose_cmd=${COMPOSE_CMD:-docker compose --env-file infra/.env -f infra/compose.yaml --profile automation}

command -v curl >/dev/null 2>&1 || { echo "curl is required" >&2; exit 1; }
command -v python3 >/dev/null 2>&1 || { echo "python3 is required for local SMTP/IMAP test" >&2; exit 1; }

mailpit_count() {
  curl -fsS "$mailpit" | python3 -c "import json,sys; print(json.load(sys.stdin)['total'])"
}

send_mail() {
  python3 - "$smtp_host" "$smtp_port" "$imap_user" "$@" <<'PY'
import smtplib, sys
from email.message import EmailMessage

host, port, to_addr, sender, subject, body, *headers = sys.argv[1:]
msg = EmailMessage()
msg["From"] = sender
msg["To"] = to_addr
msg["Subject"] = subject
for h in headers:
    k, v = h.split(":", 1)
    msg[k.strip()] = v.strip()
msg.set_content(body)
with smtplib.SMTP(host, int(port), timeout=5) as s:
    s.sendmail("" if "Return-Path:<>" in headers else sender, [to_addr], msg.as_string())
PY
}

wait_for_count() {
  target=$1
  i=0
  while [ "$i" -lt 30 ]; do
    cur=$(mailpit_count)
    if [ "$cur" -ge "$target" ]; then
      return 0
    fi
    i=$((i + 1))
    sleep 1
  done
  echo "Timed out waiting for Mailpit count >= $target (got $(mailpit_count))" >&2
  exit 1
}

before=$(mailpit_count)
send_mail "alice@example.test" "Contact inquiry 1" "Hello FleetPulse"
wait_for_count $((before + 1))

# Second message from same sender on same day, newsletter, and delivery error produce no new replies
send_mail "alice@example.test" "Contact inquiry 2" "Follow-up"
send_mail "news@example.test" "Weekly digest" "Newsletter" "List-Id:<news.example.test>" "Precedence:bulk"
send_mail "mailer-daemon@example.test" "Delivery failed" "Bounce" "Return-Path:<>"
sleep 5
after=$(mailpit_count)
[ "$after" = "$((before + 1))" ] || { echo "Expected 1 reply before restart, got $((after - before))" >&2; exit 1; }

# Restart n8n and verify 24h memory persists and unread count stays untouched
$compose_cmd restart n8n
sleep 5
send_mail "alice@example.test" "Contact inquiry 3" "After restart"
sleep 5
after_restart=$(mailpit_count)
[ "$after_restart" = "$((before + 1))" ] || { echo "Expected still 1 reply after restart, got $((after_restart - before))" >&2; exit 1; }

python3 - "$imap_host" "$imap_port" "$imap_user" "$imap_pass" <<'PY'
import imaplib, sys
host, port, user, pw = sys.argv[1:]
with imaplib.IMAP4(host, int(port)) as m:
    m.login(user, pw)
    m.select("INBOX")
    typ, data = m.search(None, "UNSEEN")
    assert typ == "OK" and len(data[0].split()) >= 5, f"Expected all test messages to remain UNSEEN, got {data}"
PY

echo "FTW-258 local IMAP integration passed: 1 reply sent, duplicates/newsletters/bounces ignored, restart preserved 24h state, messages stayed UNSEEN."
