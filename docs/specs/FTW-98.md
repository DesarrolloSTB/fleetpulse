# FTW-98: Automatic backups and restore procedure

| Field | Value |
| --- | --- |
| Jira | [FTW-98](https://brunosapedro123.atlassian.net/browse/FTW-98) |
| Owner | Esteban Narváez (DevOps/SRE) |
| Sprint | Sprint 5C |
| Spec status | Draft |
| Course requirement | #6 Cloud (AWS) |
| Product requirement | none (operations and security) |
| Branch | `feature/FTW-98-backups` |

## 1. Context

PostgreSQL already has RDS automated backups through `backup_retention_period = var.db_backup_retention_days`
(default 7 days) with point-in-time recovery. MongoDB uses a separate gp3 EBS volume for `/data/mongo`,
which survives replacement but has no snapshot policy or dump.

## 2. Requirement

- **Course requirement:** #6 protect the AWS data stores with automated backups and a restore procedure.
- **In scope:** keep RDS automated backups and document point-in-time restore; daily `mongodump` of `fleetpulse`
  from the MongoDB EC2 instance to S3, kept 7 days; one restore test of each database into an isolated target.
- **Implemented with this task:** GT06 TCP 5023 connection limit — max open connections in total (default 1000)
  and per remote IP address (default 50) under `gps.tcp` in `application.yml`, enforced in `Gt06Server`; a slot is
  always released when its connection ends. Both limits are configurable through `GPS_TCP_MAX_CONNECTIONS` and
  `GPS_TCP_MAX_CONNECTIONS_PER_ADDRESS` in every Compose file and `infra/.env.example`. The HTTP tracker path already
  has its limit (FTW-318, RateLimitFilter).
- **Out of scope:** Redis and DynamoDB (PITR already configured in PROD), Atlas mode, cross-region copies, new IAM
  roles or policies.

## 3. Contract

- **Infrastructure:** `mongo:8.0.38` includes `mongodump`, `mongorestore` and `mongosh`. `infra/scripts/mongo-backup.sh install <qa|prod>` creates the private AES256 bucket `fleetpulse-<env>-mongo-backups-<account-id>` with 7-day expiry if missing, copies itself to `/usr/local/bin/mongo-backup.sh` and enables the daily `fleetpulse-mongo-backup.timer`.
  `run <qa|prod>` streams `docker exec mongo mongodump --archive --gzip` to `s3://<bucket>/mongo/<env>/fleetpulse-<UTC>.archive.gz`. User data downloads the script and runs `install`; failure does not stop MongoDB.
- **Runbook:** `docs/devops/backups.md` has the `docker exec` restore, the manual install and checks.

## 4. Acceptance criteria

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | QA or PROD RDS instance | Its automatic backup is restored to a new instance | The four databases and the `vector` extension exist, and row counts are reported |
| 2 | MongoDB instance with the backup installed | The daily timer fires or `run <env>` runs manually | A gzip archive appears under `mongo/<env>/` and objects older than 7 days expire |
| 3 | Latest MongoDB archive | `mongorestore` runs into `fleetpulse_restore` | Position count and indexes match the backup |
| 4 | Existing MongoDB instance without the timer | `install <env>` is run by hand over SSM | The bucket exists and the systemd timer is enabled |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Static | Shell syntax and Terraform formatting/validation | `bash -n`, `terraform fmt`/`validate` | Local |
| Integration | `run` against a real `mongo:8.0.38`, then `mongorestore`: 500 of 500 positions and the unique index came back (AWS replaced by a local stand-in) | Podman | Local |
| Manual | One PostgreSQL PITR restore and one MongoDB restore; timer, S3 object and expiry | AWS CLI, SSM, `psql`, `mongosh` | QA; result recorded (pending) |

## 6. Observability

`journalctl -u fleetpulse-mongo-backup` logs each upload; S3 listing and lifecycle show retention; RDS events and retention show PostgreSQL backups.

## 7. QA and production impact

- **Validation in QA:** on the existing MongoDB instance run `install qa` by hand, run the timer once and follow `docs/devops/backups.md` on the latest backup.
- **Promotion to production:** after QA passes, merge to `main`, apply `envs/prod` and run `install prod` on the existing instance.
- **Configuration:** the bucket name includes env and account. `GPS_TCP_MAX_CONNECTIONS*` are optional Compose variables; on AWS their defaults need nothing else. The rate limit of FTW-318 was off on AWS and needs the next `terraform apply` of QA.
- **Rollback:** disable the timer and delete the bucket; revert the commit to remove the script call.

## 8. Risks and open points

- `ignore_changes = [ami, user_data]` means existing MongoDB instances need the manual `install <env>`.
- The S3 bucket is created by the script, not Terraform; deleting the environment does not delete it. The restore ran only on a local container; the one on QA is still pending.

## 9. Links

- Jira: FTW-98
- Specs: [`FTW-48.md`](FTW-48.md), [`FTW-50.md`](FTW-50.md), [`FTW-170.md`](FTW-170.md)
- Runbook: [`docs/devops/backups.md`](../devops/backups.md)
