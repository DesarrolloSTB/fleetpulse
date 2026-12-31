#!/bin/sh
# Loads the credentials and the flow from the environment, then starts n8n. Safe to run again.
set -eu
umask 077
export WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT

node <<'NODE'
const fs = require('node:fs');
const env = process.env;
const isConfigured = (value) => Boolean(value && value.trim() && value.trim() !== 'REPLACE_ME');
const port = Number(env.SMTP_PORT) || 587; // SMTP_PORT is a placeholder until a person fills it
const credentials = [
  { id: 'ftw66-smtp', name: 'FleetPulse SMTP', type: 'smtp',
    data: { host: env.SMTP_HOST, port, secure: port === 465, user: env.SMTP_USER, password: env.SMTP_PASSWORD } },
  { id: 'ftw66-hmac', name: 'FleetPulse webhook HMAC', type: 'crypto', data: { hmacSecret: env.N8N_WEBHOOK_SECRET } },
];
const flow = JSON.parse(fs.readFileSync('/opt/fleetpulse/n8n/workflow.json', 'utf8'));
const email = flow.nodes.find((node) => node.type === 'n8n-nodes-base.emailSend').parameters;
const fallback = JSON.stringify(env.ALERT_EMAIL_TO ?? 'ALERT_EMAIL_TO');
email.fromEmail = env.ALERT_EMAIL_FROM;
email.toEmail = `={{ $json.toEmail || ${fallback} }}`;
fs.writeFileSync(`${env.WORK}/credentials.json`, JSON.stringify(credentials));
fs.writeFileSync(`${env.WORK}/flow.json`, JSON.stringify(flow));

if (isConfigured(env.CONTACT_IMAP_HOST) && isConfigured(env.CONTACT_IMAP_USER) && isConfigured(env.CONTACT_IMAP_PASSWORD)) {
  const imapPort = Number(env.CONTACT_IMAP_PORT) || 993;
  const imapSecure = env.CONTACT_IMAP_SECURE ? env.CONTACT_IMAP_SECURE === 'true' : imapPort === 993;
  credentials.push(
    { id: 'ftw258-imap', name: 'FleetPulse Contact IMAP', type: 'imap',
      data: {
        host: env.CONTACT_IMAP_HOST.trim(),
        port: imapPort,
        user: env.CONTACT_IMAP_USER.trim(),
        password: env.CONTACT_IMAP_PASSWORD,
        secure: imapSecure,
        allowUnauthorizedCerts: env.CONTACT_IMAP_ALLOW_UNAUTHORIZED === 'true',
      } },
    { id: 'ftw258-postgres', name: 'FleetPulse n8n Postgres', type: 'postgres',
      data: {
        host: env.DB_POSTGRESDB_HOST || 'postgres',
        port: Number(env.DB_POSTGRESDB_PORT) || 5432,
        database: env.DB_POSTGRESDB_DATABASE || 'n8n',
        user: env.DB_POSTGRESDB_USER,
        password: env.DB_POSTGRESDB_PASSWORD,
        ssl: env.DB_POSTGRESDB_SSL_ENABLED === 'true' ? 'require' : 'disable',
        allowUnauthorizedCerts: env.DB_POSTGRESDB_SSL_REJECT_UNAUTHORIZED === 'false',
      } },
  );
  fs.writeFileSync(`${env.WORK}/credentials.json`, JSON.stringify(credentials));

  const extractAddr = (value) => {
    if (!isConfigured(value)) return '';
    const trimmed = value.trim();
    const bracketed = trimmed.match(/<([^<>\s]+@[^<>\s]+)>/);
    return (bracketed ? bracketed[1] : trimmed).toLowerCase();
  };
  const ownAddresses = [...new Set(
    [env.CONTACT_IMAP_USER, env.CONTACT_REPLY_FROM, env.ALERT_EMAIL_FROM]
      .map(extractAddr)
      .filter(Boolean),
  )];
  const replyFrom = (env.CONTACT_REPLY_FROM || env.CONTACT_IMAP_USER || env.ALERT_EMAIL_FROM || '').trim();
  const autoReply = JSON.parse(fs.readFileSync('/opt/fleetpulse/n8n/contact-auto-reply.json', 'utf8'));
  const filterNode = autoReply.nodes.find((node) => node.name === 'Filter automatic messages');
  filterNode.parameters.jsCode = filterNode.parameters.jsCode.replace(
    'const ownAddresses = [];',
    `const ownAddresses = ${JSON.stringify(ownAddresses)};`,
  );
  autoReply.nodes.find((node) => node.type === 'n8n-nodes-base.emailSend').parameters.fromEmail = replyFrom;
  fs.writeFileSync(`${env.WORK}/contact-auto-reply.json`, JSON.stringify(autoReply));
}
NODE

n8n import:credentials --input="$WORK/credentials.json"
n8n import:workflow --input="$WORK/flow.json"
n8n publish:workflow --id=ftw66-fleetpulse-events
if [ -f "$WORK/contact-auto-reply.json" ]; then
  n8n import:workflow --input="$WORK/contact-auto-reply.json"
  n8n publish:workflow --id=ftw258-contact-auto-reply
else
  n8n unpublish:workflow --id=ftw258-contact-auto-reply >/dev/null 2>&1 || true
fi
rm -rf "$WORK"
exec n8n start
