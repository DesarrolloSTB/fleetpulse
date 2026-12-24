#!/bin/bash
# FleetPulse MongoDB daily backup (FTW-98).
# Usage: mongo-backup.sh install <qa|prod> | run <qa|prod>
set -euo pipefail

ENV=${2:-}
case "$ENV" in qa|prod) ;; *) echo "usage: $0 install|run <qa|prod>"; exit 1 ;; esac

TOKEN=$(curl -fsS -X PUT http://169.254.169.254/latest/api/token \
  -H 'X-aws-ec2-metadata-token-ttl-seconds: 60')
REGION=$(curl -fsS -H "X-aws-ec2-metadata-token: $TOKEN" \
  http://169.254.169.254/latest/meta-data/placement/region)
BUCKET="fleetpulse-$ENV-mongo-backups-$(aws sts get-caller-identity --region "$REGION" --query Account --output text)"

install_backup() {
  if ! aws s3api head-bucket --bucket "$BUCKET" --region "$REGION" 2>/dev/null; then
    aws s3api create-bucket --bucket "$BUCKET" --region "$REGION"
  fi
  # Every time: an install that stopped halfway must not leave an open bucket.
  aws s3api put-bucket-encryption --bucket "$BUCKET" --region "$REGION" \
    --server-side-encryption-configuration '{"Rules":[{"ApplyServerSideEncryptionByDefault":{"SSEAlgorithm":"AES256"}}]}'
  aws s3api put-public-access-block --bucket "$BUCKET" --region "$REGION" \
    --public-access-block-configuration BlockPublicAcls=true,IgnorePublicAcls=true,BlockPublicPolicy=true,RestrictPublicBuckets=true
  aws s3api put-bucket-lifecycle-configuration --bucket "$BUCKET" --region "$REGION" \
    --lifecycle-configuration '{"Rules":[{"ID":"expire-mongo-backups","Status":"Enabled","Filter":{"Prefix":"mongo/"},"Expiration":{"Days":7}}]}'
  install -m 755 "$0" /usr/local/bin/mongo-backup.sh
  cat > /etc/systemd/system/fleetpulse-mongo-backup.service <<UNIT
[Unit]
Description=FleetPulse: daily MongoDB dump to S3
After=docker.service network-online.target
Wants=network-online.target

[Service]
Type=oneshot
ExecStart=/usr/local/bin/mongo-backup.sh run $ENV
UNIT
  cat > /etc/systemd/system/fleetpulse-mongo-backup.timer <<'UNIT'
[Unit]
Description=Run fleetpulse-mongo-backup daily

[Timer]
OnCalendar=daily
Persistent=true

[Install]
WantedBy=timers.target
UNIT
  systemctl daemon-reload
  systemctl enable --now fleetpulse-mongo-backup.timer
}

run_backup() {
  export MONGO_ROOT_PASSWORD
  MONGO_ROOT_PASSWORD=$(aws ssm get-parameter --region "$REGION" --name "/fleetpulse/$ENV/mongo/ROOT_PASSWORD" \
    --with-decryption --query Parameter.Value --output text)
  docker exec -e MONGO_ROOT_PASSWORD mongo sh -c \
    'mongodump --username root --password "$MONGO_ROOT_PASSWORD" --authenticationDatabase admin --db fleetpulse --archive --gzip' \
    | aws s3 cp - "s3://$BUCKET/mongo/$ENV/fleetpulse-$(date -u +%Y%m%dT%H%M%SZ).archive.gz" --region "$REGION"
  echo "mongo backup uploaded"
}

case "${1:-}" in
  install) install_backup ;;
  run) run_backup ;;
  *) echo "usage: $0 install|run <qa|prod>"; exit 1 ;;
esac
