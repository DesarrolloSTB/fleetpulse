#!/bin/sh
# Loads the credentials and the flow from the environment, then starts n8n. Safe to run again.
set -eu
umask 077
export WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT

node <<'NODE'
const fs = require('node:fs');
const env = process.env;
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
NODE

n8n import:credentials --input="$WORK/credentials.json"
n8n import:workflow --input="$WORK/flow.json"
n8n publish:workflow --id=ftw66-fleetpulse-events
rm -rf "$WORK"
exec n8n start
