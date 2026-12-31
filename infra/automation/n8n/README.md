# n8n alerts

## Test locally

Create `infra/.env` from `infra/.env.example`, then start only PostgreSQL, n8n,
and Mailpit:

```sh
docker compose --env-file infra/.env -f infra/compose.yaml --profile automation up -d postgres n8n mailpit
sh infra/automation/n8n/test-flow.sh
```

Open the editor at <http://localhost:5678> and Mailpit at <http://localhost:8025>.
The webhook test uses localhost only; Mailpit does not send real email. If you set
`N8N_WEBHOOK_SECRET` in the shell, use the same value when running the test script.

If your PostgreSQL volume is older than FTW-66, create the database once:
`docker compose -f infra/compose.yaml exec postgres createdb -U fleetpulse n8n`.

## Open the AWS editor

Start a local SSM port-forward to an instance in the target environment:

```sh
aws ssm start-session --target i-INSTANCE_ID --document-name AWS-StartPortForwardingSession --parameters '{"portNumber":["5678"],"localPortNumber":["5678"]}'
```

Then open <http://localhost:5678>. The editor is not exposed through Caddy.

## Fill SMTP settings

After Terraform creates the parameters, fill these values under
`/fleetpulse/<env>/env/` in SSM Parameter Store: `SMTP_HOST`, `SMTP_PORT`,
`SMTP_USER`, `SMTP_PASSWORD`, `ALERT_EMAIL_FROM`, and `ALERT_EMAIL_TO`.
`SMTP_PASSWORD` is a SecureString. Terraform generates `N8N_WEBHOOK_SECRET`;
do not replace it manually.

## Contact mailbox auto-reply (FTW-258)

To enable `contact-auto-reply.json`, set `CONTACT_IMAP_HOST`, `CONTACT_IMAP_USER`,
and `CONTACT_IMAP_PASSWORD` (plus optional `CONTACT_IMAP_PORT` and `CONTACT_REPLY_FROM`).
When any of those three variables is empty, n8n starts normally with the flow off.

Verify the JSON and message filter without Docker:

```sh
sh infra/automation/n8n/test-contact-auto-reply.sh --unit
```
