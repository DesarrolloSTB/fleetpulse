# Backups and restore (FTW-98)

- **PostgreSQL:** RDS automated backups and point-in-time recovery, `backup_retention_period = var.db_backup_retention_days`
  (default 7) on `fleetpulse-<env>-pg`.
- **MongoDB (`mongo_mode = "ec2"`):** `fleetpulse-mongo-backup.timer` runs `mongo-backup.sh run <env>` daily.
  It streams `docker exec mongo mongodump --archive --gzip` to
  `s3://fleetpulse-<env>-mongo-backups-<account-id>/mongo/<env>/fleetpulse-<UTC>.archive.gz`.
  The bucket is private, AES256, and expires objects after 7 days.
- **Status:** the MongoDB dump and restore ran on a local container. No restore on AWS yet: run the checks and record date, target and result.

## Install on an existing MongoDB instance

The `mongo:8.0.38` image already has `mongodump`, `mongorestore` and `mongosh`. Existing instances ignore
`user_data` changes, so install over SSM. Use `test` for QA or `main` for PROD (the task branch before merge):

```bash
BRANCH=test
curl -fsSL "https://raw.githubusercontent.com/DesarrolloSTB/fleetpulse/$BRANCH/infra/scripts/mongo-backup.sh" -o /tmp/mongo-backup.sh
sudo bash /tmp/mongo-backup.sh install qa   # prod for production
```

**Check:** `systemctl list-timers fleetpulse-mongo-backup.timer`; run once with `sudo /usr/local/bin/mongo-backup.sh run qa` and list `s3://$BUCKET/mongo/$ENV/` (see variables below).

## 1. Restore PostgreSQL from an automatic backup

```bash
export ENV=qa REGION=us-east-1
SRC="fleetpulse-$ENV-pg" TARGET="fleetpulse-$ENV-pg-restore"
INFO=$(aws rds describe-db-instances --region "$REGION" --db-instance-identifier "$SRC" --query 'DBInstances[0].{latest:LatestRestorableTime,sg:VpcSecurityGroups[0].VpcSecurityGroupId,subnet:DBSubnetGroup.DBSubnetGroupName}')
RESTORE_TIME=$(echo "$INFO" | sed -n 's/.*"latest": "\([^"]*\)".*/\1/p'); SG=$(echo "$INFO" | sed -n 's/.*"sg": "\([^"]*\)".*/\1/p'); SUBNET=$(echo "$INFO" | sed -n 's/.*"subnet": "\([^"]*\)".*/\1/p')
aws rds restore-db-instance-to-point-in-time --region "$REGION" --source-db-instance-identifier "$SRC" --target-db-instance-identifier "$TARGET" --restore-time "$RESTORE_TIME" --db-instance-class db.t3.micro --db-subnet-group-name "$SUBNET" --vpc-security-group-ids "$SG" --no-publicly-accessible
aws rds wait db-instance-available --region "$REGION" --db-instance-identifier "$TARGET"
```

On a replica (SSM session), check the restored data:

```bash
export ENV=qa REGION=us-east-1
DB=$(aws rds describe-db-instances --region "$REGION" --db-instance-identifier "fleetpulse-$ENV-pg-restore" --query 'DBInstances[0].Endpoint.Address' --output text)
export PGPASSWORD=$(aws ssm get-parameter --region "$REGION" --name "/fleetpulse/$ENV/env/POSTGRES_PASSWORD" --with-decryption --query Parameter.Value --output text)
docker run --rm -e PGPASSWORD postgres:16-alpine psql -h "$DB" -U fleetpulse -d fleetpulse -c "SELECT (SELECT count(*) FROM vehicle) AS vehicles, (SELECT count(*) FROM account) AS accounts, (SELECT count(*) FROM pg_extension WHERE extname = 'vector') AS pgvector;"
docker run --rm -e PGPASSWORD postgres:16-alpine psql -h "$DB" -U fleetpulse -d postgres -Atc "SELECT datname FROM pg_database WHERE datname IN ('fleetpulse','keycloak','fleetpulse_cms','n8n') ORDER BY 1;"
```

**Check:** `pgvector` is `1`, the four names are listed and counts match backup time. Delete:
`aws rds delete-db-instance --region "$REGION" --db-instance-identifier "$TARGET" --skip-final-snapshot`.

## 2. Restore MongoDB from the new backup

Over SSM on the MongoDB instance, restore the newest archive into `fleetpulse_restore`:

```bash
export ENV=qa REGION=us-east-1
MONGO=$(aws ec2 describe-instances --region "$REGION" \
  --filters "Name=tag:Name,Values=fleetpulse-$ENV-mongo" "Name=instance-state-name,Values=running" \
  --query 'Reservations[0].Instances[0].InstanceId' --output text)
aws ssm start-session --region "$REGION" --target "$MONGO"
# Inside the MongoDB instance:
export ENV=qa REGION=us-east-1
BUCKET="fleetpulse-$ENV-mongo-backups-$(aws sts get-caller-identity --query Account --output text)"
KEY=$(aws s3api list-objects-v2 --bucket "$BUCKET" --prefix "mongo/$ENV/" --query 'reverse(sort_by(Contents,&LastModified))[0].Key' --output text)
export MONGO_ROOT_PASSWORD=$(aws ssm get-parameter --region "$REGION" --name "/fleetpulse/$ENV/mongo/ROOT_PASSWORD" --with-decryption --query Parameter.Value --output text)
docker exec -e MONGO_ROOT_PASSWORD mongo sh -c 'mongosh --quiet -u root -p "$MONGO_ROOT_PASSWORD" --authenticationDatabase admin fleetpulse_restore --eval "db.dropDatabase()"'
aws s3 cp "s3://$BUCKET/$KEY" - | docker exec -i -e MONGO_ROOT_PASSWORD mongo sh -c 'mongorestore --username root --password "$MONGO_ROOT_PASSWORD" --authenticationDatabase admin --nsFrom "fleetpulse.*" --nsTo "fleetpulse_restore.*" --archive --gzip'
docker exec -e MONGO_ROOT_PASSWORD mongo sh -c 'mongosh --quiet -u root -p "$MONGO_ROOT_PASSWORD" --authenticationDatabase admin fleetpulse_restore --eval "printjson({positions: db.positions.countDocuments(), indexes: db.positions.getIndexes().map(i => i.name)})"'
```

**Check:** positions above zero after a normal day and indexes include `uniq_positions_vehicle_time`,
`ttl_positions_expires_at` and `idx_positions_account_vehicle_time`. Drop `fleetpulse_restore` when done.
For a real recovery, stop the services writing to MongoDB and restore into `fleetpulse` with `--drop`.
