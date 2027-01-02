# AWS deploy runbook (QA and PROD)

Step-by-step procedure to provision the AWS infrastructure, prepare the host and
deploy FleetPulse to QA (`test` branch) and production (`main` branch).

Scope: FTW-40 (deployment) on top of the infrastructure from FTW-48
(`infra/terraform/`) and the per-environment Compose files from FTW-5
(`infra/compose.qa.yaml`, `infra/compose.prod.yaml`).

> **Never deploy with `infra/compose.yaml`.** That file is local development only:
> Keycloak `start-dev`, default passwords and a local DynamoDB. On a server, always
> use `infra/compose.qa.yaml` or `infra/compose.prod.yaml`.

> **Nothing in this runbook is committed with secrets.** `backend.hcl`,
> `terraform.tfvars`, `.env` and every private key are git-ignored. Only the
> `.example` files and this document go into the repository.

---

## 1. Current topology (read before validating)

Terraform in `infra/terraform/` provisions, per environment:

- VPC with 2 public + 2 private subnets in 2 AZs, Internet Gateway, no NAT.
- Security groups: `app` (attached to the EC2) and `data` (5432/6379 from `app` only).
- One EC2 instance (Amazon Linux 2023) with an Elastic IP and an IAM instance
  profile (SSM Session Manager, S3 backups, CloudWatch Logs, `fleetpulse-*`
  secrets/parameters).
- S3 backups bucket with the 6.2 lifecycle and the DynamoDB `command_audit` table
  plus its VPC gateway endpoint.

What Terraform does **not** create yet: ALB (FTW-52), NLB, Route 53, RDS,
ElastiCache, Atlas. Those are the documented 6.2 evolution
(`docs/devops/terraform.md`, section 1). Consequence for this runbook:

- Today the **public entry point is Caddy on the EC2 host** (Elastic IP), and
  Caddy terminates TLS on 80/443. DNS points at the Elastic IP.
- The `app` security group currently allows **80 and 443 from `0.0.0.0/0`** and
  **5023 from `var.gps_cidr_blocks`** (default `0.0.0.0/0`). SSH (22) is allowed
  **only from `var.admin_cidr`**.
- The checks in section 9 are written for that topology. Section 9.2b describes
  the ALB variant: once the ALB exists, port 80 on the instance must be reachable
  **only** from the ALB security group and 443 must leave the instance security
  group.

---

## 2. Infrastructure verification (FTW-40)

Re-run these local checks before every `apply`. None of them talks to AWS.

| Check | Command | Expected |
| --- | --- | --- |
| Formatting | `terraform fmt -check -recursive infra/terraform` | exit 0 |
| QA schema | `cd infra/terraform/envs/qa && terraform init -backend=false && terraform validate` | `Success! The configuration is valid.` |
| PROD schema | `cd infra/terraform/envs/prod && terraform init -backend=false && terraform validate` | `Success! The configuration is valid.` |
| Compose ports | review the `ports:` blocks of `infra/compose.qa.yaml` / `.prod.yaml` | only `caddy` (80, 443) and `gps-gateway` (5023) publish; postgres, mongodb, redis and keycloak use `expose` only |

`expose:` publishes nothing on the host; it only documents the port inside the
Docker network. A service is reachable from the internet only if it has a
`ports:` entry **and** the security group allows it.

Verified state at the time of writing (FTW-40, part B):

- `postgres`, `mongodb`, `redis`, `keycloak`, `core-api`, `api-gateway`,
  `assistant`, `n8n`, `cms`, `landing`, `fleet-app`, `customer-page`:
  `expose` only.
- `caddy`: `80:80`, `443:443`, `443:443/udp` (TLS + ACME).
- `gps-gateway`: `expose` 8082 inside the network plus
  `${GPS_TCP_BIND_ADDRESS:-0.0.0.0}:5023:5023` for GPS devices (see 9.2).
- EC2 security group: 80/443 from `0.0.0.0/0`, 5023 from `var.gps_cidr_blocks`,
  22 from `var.admin_cidr` only. No ALB exists yet, so the "80 only from the ALB
  security group" rule (FTW-52) cannot be enforced today; see 9.2b.

---

## 3. Prerequisites

| Item | Notes |
| --- | --- |
| Terraform | `>= 1.6.0` (provider `hashicorp/aws >= 5.0, < 7.0`) |
| AWS CLI v2 | with a profile per account (`AWS_PROFILE`) |
| One AWS account per environment | QA and PROD must not share an account. If they ever do, change `command_audit_table_name` in one `envs/*/main.tf` |
| Permissions | create VPC/subnets/SG/EC2/EIP/IAM/S3/DynamoDB and read/write the state bucket |
| Repo checkout | same commit on `test` (QA) and `main` (PROD) |
| SSH keys | one key pair per team member (section 6) |
| Domain | `qa.<domain>` for QA and `<domain>` for PROD, with DNS access (Cloudflare) |

Set the account once per shell:

```bash
export AWS_PROFILE=fleetpulse-qa      # fleetpulse-prod for production
aws sts get-caller-identity           # confirm the account id before any apply
```

---

## 4. Remote state (once per account)

Terraform cannot create its own backend. In **each** account:

```bash
export ACCOUNT_ID=$(aws sts get-caller-identity --query Account --output text)

aws s3api create-bucket \
  --bucket "fleetpulse-terraform-state-${ACCOUNT_ID}" \
  --region us-east-1
aws s3api put-bucket-versioning \
  --bucket "fleetpulse-terraform-state-${ACCOUNT_ID}" \
  --versioning-configuration Status=Enabled
aws s3api put-bucket-encryption \
  --bucket "fleetpulse-terraform-state-${ACCOUNT_ID}" \
  --server-side-encryption-configuration \
  '{"Rules":[{"ApplyServerSideEncryptionByDefault":{"SSEAlgorithm":"AES256"}}]}'
aws s3api put-public-access-block \
  --bucket "fleetpulse-terraform-state-${ACCOUNT_ID}" \
  --public-access-block-configuration \
  BlockPublicAcls=true,IgnorePublicAcls=true,BlockPublicPolicy=true,RestrictPublicBuckets=true

aws dynamodb create-table --table-name fleetpulse-terraform-locks \
  --attribute-definitions AttributeName=LockID,AttributeType=S \
  --key-schema AttributeName=LockID,KeyType=HASH \
  --billing-mode PAY_PER_REQUEST
```

Then configure the backend from the template (never commit the filled file):

```bash
cd infra/terraform
cp backend.hcl.example backend.hcl
```

Edit `backend.hcl`:

- `bucket = "fleetpulse-terraform-state-<account-id>"` (the bucket of **that** account).
- `key`: `fleetpulse/qa/terraform.tfstate` in QA, `fleetpulse/prod/terraform.tfstate` in PROD.
  **The key must differ per environment** so the two states never mix.
- `region = "us-east-1"`, `dynamodb_table = "fleetpulse-terraform-locks"`, `encrypt = true`.

The ignore rule matches the name `backend.hcl` exactly, so do not invent
`backend.qa.hcl` / `backend.prod.hcl` inside the repository. Either edit the same
`infra/terraform/backend.hcl` before switching accounts, or keep one copy per
account outside the repo (for example `~/.aws/fleetpulse/backend.qa.hcl`) and pass
its path to `init`.

---

## 5. Configure variables, init, plan and apply (per account)

Repeat the whole section once per environment, with the matching AWS profile and
`backend.hcl`.

### 5.1 QA

```bash
export AWS_PROFILE=fleetpulse-qa
cd infra/terraform/envs/qa

cp terraform.tfvars.example terraform.tfvars
# edit terraform.tfvars:
#   admin_cidr      = "<your public IP>/32"   (required, no default)
#   gps_cidr_blocks = ["<operator CIDR>"]      (narrow the default 0.0.0.0/0)
# optional: aws_region, instance_type (t3.medium), root_volume_size (60)

terraform init -backend-config=../../backend.hcl
terraform validate
terraform plan -out=qa.tfplan
```

Review the plan (it must create the VPC, subnets, SGs, EC2, EIP, IAM role, S3
bucket, DynamoDB table and the gateway endpoint, and nothing else), then:

```bash
terraform apply qa.tfplan
terraform output instance_public_ip
```

### 5.2 PROD

```bash
export AWS_PROFILE=fleetpulse-prod
cd infra/terraform/envs/prod

cp terraform.tfvars.example terraform.tfvars
# edit terraform.tfvars:
#   admin_cidr      = "<office/VPN CIDR>/32"
#   gps_cidr_blocks = ["<operator CIDR>"]   (never 0.0.0.0/0 in PROD)
# optional: instance_type (m6i.large), root_volume_size (100)

terraform init -backend-config=../../backend.hcl
terraform validate
terraform plan -out=prod.tfplan
terraform apply prod.tfplan
terraform output instance_public_ip
```

Rules that avoid the usual accidents:

- Run `plan` and read it. `apply` without a reviewed plan is not allowed for PROD.
- `terraform.tfvars` and `backend.hcl` are git-ignored; keep them out of chats and screenshots.
- Never run `apply` with credentials for the wrong account: `aws sts get-caller-identity` first.
- Use `-target` only for recovery; a normal apply keeps state coherent.

### 5.3 DNS

Create the A record pointing at the Elastic IP of each environment:

| Environment | Record | Value |
| --- | --- | --- |
| QA | `qa.<domain>` | QA `instance_public_ip` |
| PROD | `<domain>` | PROD `instance_public_ip` |

Caddy obtains the Let's Encrypt certificate with HTTP-01, so the record must
resolve directly to the instance during the first issuance (Cloudflare: **DNS
only**, grey cloud). If the record stays proxied, either switch it to DNS-only or
install a Cloudflare origin certificate in Caddy. Once the certificate exists the
proxy can be re-enabled.

---

## 6. SSH access for the three team members

Preferred access is **SSM Session Manager**: the instance role already includes
`AmazonSSMManagedInstanceCore`, so no inbound port is needed.

```bash
# The env outputs print the Elastic IP, not the instance id; find the id by tag:
aws ec2 describe-instances \
  --filters 'Name=tag:Name,Values=fleetpulse-qa-app' 'Name=instance-state-name,Values=running' \
  --query 'Reservations[].Instances[].InstanceId' --output text

aws ssm start-session --target <instance-id>     # needs the Session Manager plugin locally
```

Direct SSH is the fallback. The security group allows 22 only from
`var.admin_cidr`, so every member must connect from inside that CIDR (office,
VPN) or use SSM. If members work from different networks, do **not** widen the
rule to `0.0.0.0/0`: use SSM, or set `admin_cidr` to the office/VPN range and
keep personal access through SSM.

Adding the keys (each member does step 1 locally; one operator does steps 2–3):

```bash
# 1. Each member generates their own key pair and sends ONLY the public half.
ssh-keygen -t ed25519 -C "<name>@fleetpulse" -f ~/.ssh/fleetpulse_<name>
cat ~/.ssh/fleetpulse_<name>.pub        # paste this in the team channel, never the private key

# 2. On the instance (as ec2-user, or through SSM):
mkdir -p ~/.ssh && chmod 700 ~/.ssh
# append each public key on its own line, one per member:
echo 'ssh-ed25519 AAAA... <name>@fleetpulse' >> ~/.ssh/authorized_keys
chmod 600 ~/.ssh/authorized_keys

# 3. Verify each member can log in, then record who owns which key.
ssh -i ~/.ssh/fleetpulse_<name> ec2-user@<host> 'whoami && hostname'
```

Rules:

- Never commit a key, public or private, to the repository. `authorized_keys` lives on the host only.
- One key pair per person; no shared keys, so access can be revoked individually (delete that line).
- There is no CI deploy key: `deploy.yml` only pushes images to Docker Hub and the
  replicas pull them with `fleetpulse-sync` (FTW-48), so CI never opens an SSH
  session. SSH is for humans only (see `docs/devops/ci-cd.md`).
- Removing a member: delete their line, then `ssh-keygen -R <host>` on their machine.

---

## 7. Host bootstrap and `.env`

### 7.1 Docker and the Compose plugin

The AMI selected by `modules/compute` is **Amazon Linux 2023**, and its
`user_data.sh` already installs Docker Engine and the Compose v2 plugin:

```bash
dnf install -y docker git
systemctl enable --now docker
dnf install -y docker-compose-plugin
usermod -aG docker ec2-user
```

Verify (no action needed if user-data ran):

```bash
docker version
docker compose version          # v2.x; the `docker compose` subcommand, not `docker-compose`
sudo systemctl status docker --no-pager
groups                          # ec2-user must include docker (log out and back in after user-data)
```

If the AMI is ever changed to **Ubuntu**, replace the block above with:

```bash
sudo apt-get update
sudo apt-get install -y ca-certificates curl gnupg git
sudo install -m 0755 -d /etc/apt/keyrings
curl -fsSL https://download.docker.com/linux/ubuntu/gpg | sudo gpg --dearmor -o /etc/apt/keyrings/docker.gpg
sudo chmod a+r /etc/apt/keyrings/docker.gpg
echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.gpg] \
https://download.docker.com/linux/ubuntu $(. /etc/os-release && echo "$VERSION_CODENAME") stable" \
  | sudo tee /etc/apt/sources.list.d/docker.list >/dev/null
sudo apt-get update
sudo apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
sudo systemctl enable --now docker
sudo usermod -aG docker "$USER"
```

### 7.2 Repository on the host

```bash
# QA host (branch test) / PROD host (branch main)
git clone <repo-url> ~/fleetpulse
cd ~/fleetpulse
git checkout test          # main in PROD
```

### 7.3 Create `infra/.env` with new secrets

```bash
cd ~/fleetpulse
cp infra/.env.example infra/.env
chmod 600 infra/.env

# Generate fresh values (never reuse the local development ones):
openssl rand -hex 32   # POSTGRES_PASSWORD
openssl rand -hex 32   # MONGO_INITDB_ROOT_PASSWORD
openssl rand -hex 32   # MONGO_APP_PASSWORD
openssl rand -hex 32   # REDIS_PASSWORD
openssl rand -hex 32   # KEYCLOAK_ADMIN_PASSWORD
openssl rand -hex 32   # KEYCLOAK_BACKEND_SECRET
openssl rand -hex 32   # N8N_ENCRYPTION_KEY
openssl rand -hex 32   # CMS_API_TOKEN
```

Edit `infra/.env` and set, at minimum:

| Variable | QA | PROD |
| --- | --- | --- |
| `POSTGRES_USER` / `POSTGRES_PASSWORD` | new secret | new secret |
| `MONGO_INITDB_ROOT_USERNAME` / `_PASSWORD` | new secret | new secret |
| `MONGO_APP_USERNAME` / `MONGO_APP_PASSWORD` | new secret | new secret |
| `REDIS_PASSWORD` | new secret | new secret |
| `KEYCLOAK_ADMIN` / `KEYCLOAK_ADMIN_PASSWORD` | new secret | new secret |
| `KEYCLOAK_BACKEND_SECRET` | new secret | new secret |
| `N8N_ENCRYPTION_KEY` | new secret | new secret |
| `PUBLIC_HOSTNAME` | `qa.<domain>` | `<domain>` |
| `SITE_ADDRESS` | `qa.<domain>` (Caddy issues the certificate) | `<domain>` |
| `ACME_EMAIL` | `ops@<domain>` | `ops@<domain>` |
| `SENTRY_ENVIRONMENT` | `qa` | `production` |
| `RETENTION_DAYS_OVERRIDE` | `14` | leave unset (plan-based 7/30/90) |
| `*_IMAGE` | `:qa` or the sha built by CI | the release version, e.g. `<user>/fleetpulse-core-api:0.1.0` (section 8.1) |

Notes:

- `PUBLIC_HOSTNAME` is the hostname without scheme; `SITE_ADDRESS` is what Caddy
  listens on. When the ALB terminates TLS, `SITE_ADDRESS` becomes `:80`.
  The Keycloak realm (`infra/keycloak/realm-fleetpulse.json`) also reads `PUBLIC_HOSTNAME`
  and is imported on the first start in QA and PROD.
- `infra/.env.example` declares `KEYCLOAK_ADMIN`, `KEYCLOAK_ADMIN_PASSWORD` and
  `KEYCLOAK_BACKEND_SECRET` twice (the second block wins). Edit **one** place and
  delete the duplicate lines so the value you see is the value Compose uses.
- Every value that Compose reads with `${VAR:?Define ...}` must be present, or
  `docker compose` stops with an error.
- `infra/.env` stays on the host with mode `600`. Never commit it, never paste it into
  an issue.

Sanity-check the file before starting anything:

```bash
grep -nE '^(POSTGRES_PASSWORD|MONGO_APP_PASSWORD|REDIS_PASSWORD|KEYCLOAK_BACKEND_SECRET|N8N_ENCRYPTION_KEY)=' infra/.env
docker compose --env-file infra/.env -f infra/compose.qa.yaml config -q   # QA; compose.prod.yaml in PROD
```

---

## 8. Deploy the stack

```bash
# QA host
cd ~/fleetpulse
git fetch --prune origin && git checkout test && git pull --ff-only
docker compose --env-file infra/.env -f infra/compose.qa.yaml pull
docker compose --env-file infra/.env -f infra/compose.qa.yaml up -d --remove-orphans
```

```bash
# PROD host
cd ~/fleetpulse
git fetch --prune origin && git checkout main && git pull --ff-only
docker compose --env-file infra/.env -f infra/compose.prod.yaml pull
docker compose --env-file infra/.env -f infra/compose.prod.yaml up -d --remove-orphans
```

- Never `-f infra/compose.yaml` on a server: it is the local file (Keycloak
  `start-dev`, default passwords, DynamoDB Local).
- Every service in the file needs a published image. If a service has no image
  yet (the front-end apps and `cms` depend on FTW-47), `pull` fails for it: either
  publish the images first or start only the services that exist, for example
  `docker compose ... up -d postgres mongodb redis keycloak core-api api-gateway gps-gateway caddy`.
- The CI pipeline does **not** run these commands (FTW-48): `deploy.yml` only
  publishes the images and each replica's `fleetpulse-sync` timer repeats the
  `fetch` / `pull` / `up -d` sequence from `test` (QA) or `main` (prod) every 5
  minutes. This manual path is for debugging and recovery.
- Check progress with `docker compose -f infra/compose.<env>.yaml ps` and
  `docker compose -f infra/compose.<env>.yaml logs -f caddy api-gateway core-api`.

### 8.1 Release versioning (Semantic Versioning)

The root `VERSION` file is the single source of the release version, in
`MAJOR.MINOR.PATCH` form ([semver.org](https://semver.org)). Gradle reads it
(`<version>-SNAPSHOT` for the jars) and `deploy.yml` validates it.

| Push to | Image tags published |
| --- | --- |
| `test` (QA) | `<svc>-<sha>`, `<svc>-qa` |
| `main` (PROD) | `<svc>-<sha>`, `<svc>-prod`, `<svc>-<MAJOR.MINOR.PATCH>` |

`<svc>` is the backend service name (`core-api`, ...) in
`<user>/fleetpulsebackend`, or `fleet-app` in `<user>/fleetpulsefrontend`. Every
image with a Dockerfile gets them, so the fleet app follows the same scheme.

Rules:

- Bump `VERSION` in the PR that goes from `test` to `main`: **MAJOR** for a
  breaking change to a public API or the data model, **MINOR** for a new
  backwards-compatible feature, **PATCH** for a fix only.
- A release tag is immutable. If `<user>/<repo>:<svc>-<version>` already
  exists, the PROD deploy fails with "Bump VERSION"; it never overwrites it.
- After the PROD deploy succeeds, tag the merge commit so the code and the
  images share the version:

  ```bash
  git switch main && git pull --ff-only
  git tag -a "v$(cat VERSION)" -m "FTW-40: release $(cat VERSION)"
  git push origin "v$(cat VERSION)"
  ```

- Rollback in PROD: set the four `*_IMAGE` variables in `.env` to the previous
  release (for example `:0.1.0`) and run the `pull` / `up -d` commands above.

The first release deployed by FTW-40 is `0.1.0`.

One-time Keycloak step after the first deploy: add
`https://<host>/app/callback` to the `fleetpulse-web` client (realm `fleetpulse`)
in the Keycloak admin console, as described in
[manual-deploy.md](manual-deploy.md#7-keycloak-redirect-uri-setup). Without it the
login redirect is rejected.

For an existing realm, the "Remember me" values from the realm file are not
applied again. Set them once per environment (after `kcadm.sh config credentials`
inside the keycloak container):

```bash
docker compose -f infra/compose.qa.yaml exec keycloak \
  /opt/keycloak/bin/kcadm.sh update realms/fleetpulse \
  -s ssoSessionIdleTimeoutRememberMe=2592000 -s ssoSessionMaxLifespanRememberMe=2592000
```

---

## 9. Validation checklist

Run it on the QA host after the first deploy, and on PROD after every promotion.
Replace `<host>` with the public hostname (`qa.<domain>` / `<domain>`) or, once it
exists, the ALB DNS name.

### 9.1 Ingress health (through the public entry point)

```bash
curl -fsS  https://<host>/healthz
# expected: ok

curl -fsSI https://<host>/app/
# expected: HTTP 200

curl -fsS  https://<host>/app/config.json
# expected: JSON with apiBaseUrl, wsBaseUrl, keycloakUrl, keycloakRealm, keycloakClientId

curl -fsS  https://<host>/auth/realms/fleetpulse/.well-known/openid-configuration | head -c 200
# expected: OIDC discovery document (Keycloak behind Caddy)

curl -i https://<host>/api/v1/vehicles
# expected: 401 Unauthorized without a bearer token
```

### 9.2 Nothing internal is reachable from the internet

From a machine **outside** the VPC (not the instance itself):

```bash
for p in 5432 27017 6379 8080 8081 8082 9000 1337 4173 4174; do
  timeout 5 bash -c "</dev/tcp/<EIP>/$p" 2>/dev/null && echo "OPEN $p" || echo "closed $p"
done
# expected: every line says closed
```

Port 80/443 is the intended entry point today (Caddy). Port 5023 is open to
`var.gps_cidr_blocks`; if that is `0.0.0.0/0`, devices everywhere can reach it and
the check must be read accordingly — narrow it to the operator ranges.

On the host, confirm that only the expected listeners exist:

```bash
sudo ss -ltnp | grep -E ':(80|443|5023)\b'   # only caddy (80/443) and gps-gateway (5023)
docker compose -f infra/compose.qa.yaml port postgres 5432   # expected: no output
docker compose -f infra/compose.qa.yaml ps --format 'table {{.Name}}\t{{.Ports}}'
# expected: only caddy and gps-gateway show 0.0.0.0:...; the rest show the exposed port only
```

### 9.2b When the ALB is provisioned (FTW-52 target state)

The ALB comes from FTW-52, not from FTW-48. Once it exists, this must hold and
must be checked:

```bash
# Instance security group must accept 80 only from the ALB security group:
aws ec2 describe-security-groups --group-ids <app-sg-id> \
  --query 'SecurityGroups[0].IpPermissions' --output json
# expected: tcp/80 with UserIdGroupPairs = <alb-sg-id>, tcp/22 from admin_cidr,
#           and NO 0.0.0.0/0 on 80 or 443

# Direct access to the instance must fail, only the ALB answers:
curl -m 5 -sS http://<EIP>/healthz || echo "blocked (expected)"
curl -fsS https://<alb-dns-name>/healthz          # expected: ok
```

At that point Caddy stops doing TLS (`SITE_ADDRESS=:80`), the ALB listener owns
443 with the ACM certificate, and the target group health check is
`GET /healthz` expecting `200`.

### 9.3 Databases are not reachable from outside

```bash
# From the instance: the containers talk to each other on the internal network.
# Run each check through `sh -c` so the variables are read from the container env.
docker compose -f infra/compose.qa.yaml exec -T postgres \
  sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "select 1;"'
docker compose -f infra/compose.qa.yaml exec -T redis \
  sh -c 'redis-cli --no-auth-warning -a "$REDIS_PASSWORD" ping'
docker compose -f infra/compose.qa.yaml exec -T mongodb \
  sh -c 'mongosh --quiet -u "$MONGO_INITDB_ROOT_USERNAME" -p "$MONGO_INITDB_ROOT_PASSWORD" \
  --authenticationDatabase admin --eval "db.runCommand({ ping: 1 }).ok"'
# expected: 1 / PONG / 1
```

Combine with 9.2: if `5432`, `27017` and `6379` are closed from the internet and
the `data` security group only accepts 5432/6379 from the `app` group, the
databases are not exposed.

### 9.4 Login and vehicle list (web)

1. Open `https://<host>/app/` in a private window.
2. Sign in through Keycloak (`/auth/realms/fleetpulse`); the redirect must return
   to `/app/callback` and land on the dashboard.
3. Open the vehicle list: it must load from `https://<host>/api/...` with the
   bearer token (HTTP 200, no CORS error in the browser console).
4. Optional: create a test user in Keycloak and confirm the login works for a
   non-admin role.

### 9.5 Container state

```bash
docker compose -f infra/compose.qa.yaml ps        # every service "running", health "healthy"
docker compose -f infra/compose.qa.yaml logs --since 15m | grep -iE 'error|exception' | head
df -h /                                            # root volume has room for images and volumes
```

Checklist to close the deployment:

- [ ] `terraform fmt -check -recursive` and `terraform validate` pass in both envs.
- [ ] `plan` reviewed and `apply` finished without errors; `instance_public_ip` recorded.
- [ ] DNS resolves `<host>` to the Elastic IP; certificate issued.
- [ ] `https://<host>/healthz` returns `ok`.
- [ ] `/api/v1/vehicles` returns 401 without a token.
- [ ] `5432`, `27017`, `6379`, `8080`, `8081`, `8082` are closed from the internet.
- [ ] Only `caddy` (80/443) and `gps-gateway` (5023) publish ports on the host.
- [ ] Login through Keycloak works and the vehicle list loads.
- [ ] Three team members can reach the host (SSM or SSH from `admin_cidr`).
- [ ] `.env` is mode `600`, contains fresh secrets and is not in git.

### 9.6 Check and go back (planned — Amazon API Gateway, FTW-208)

> **Planned:** run this section only after `FTW-207`, `FTW-210`, `FTW-211`, and AWS apply for
> `FTW-206`/`FTW-209` land in QA. See [ADR-033](../adr/ADR-033-amazon-api-gateway.md) and
> [FTW-208](../specs/FTW-208.md).

Apply order: `envs/shared` first (creates only the internal listener), then `envs/qa`. Read each
plan before applying, and stop if it changes `COMPOSE_PROFILES` or the number of `replicas`
without wanting it.

1. **Add the audience to the tokens** (FTW-211): apply `envs/qa` and replace the replicas one by one
   ([terraform.md](terraform.md)). Sign in to the web app and decode the access token: `iss` must be
   `https://<host>/auth/realms/fleetpulse`, and `aud` must have `fleetpulse-web`.

2. **Send the apps to the API Gateway** (FTW-210), only after step 1:
   - Web: add `PUBLIC_API_ORIGIN = "<api-base-url>"` (without `/api`) to `extra_env` in `envs/qa`,
     keeping all values that `extra_env` already has (do not replace them), and apply. The replicas
     read it in their next sync. `/app/config.json` must show the new `apiBaseUrl` and a `wsBaseUrl`
     on the web host.
   - Windows and Android: set the repository variable `FLEET_API_ORIGIN_PROD` before the release of PROD.

3. **Check the API Gateway path** (replace `<api-base-url>` and `<web-origin>` with QA values;
   optionally export `API_GATEWAY_ACCESS_TOKEN` from a browser session to also check `GET /api/v1/me`):

   Before switching the apps to `<api-base-url>`, verify two things that only AWS can answer:
   (a) the JWT authorizer can read `https://<host>/auth/realms/fleetpulse/.well-known/openid-configuration`
   through the course Cloudflare proxy (which returned `403` to GitHub runners in `FTW-277`), and
   (b) which header carries the real client IP, because the per-IP rate limits of `FTW-318` depend on it.

   ```bash
   bash infra/scripts/check-api-gateway.sh <api-base-url> <web-origin>
   ```

   Confirm `200` on `/api/v1/plans`, `401` on `/api/v1/me` without token, `400 VALIDATION_ERROR` on
   empty `/api/v1/signup`, `404 DEVICE_NOT_FOUND` on `/api/osmand` with unknown IMEI, allowed vs
   disallowed CORS preflights, and `101 Switching Protocols` on `<web-origin>/ws`. Then complete
   the manual web login check (list/edit vehicle and create a share link).

4. **Go back (rollback before `FTW-212` removes Spring `api-gateway`):**
   - Remove `PUBLIC_API_ORIGIN` (web) or `FLEET_API_ORIGIN_PROD` (apps, new release), and/or
     set `CORE_API_UPSTREAM: api-gateway:8080` and `GPS_GATEWAY_UPSTREAM: api-gateway:8080` for
     Caddy in `infra/compose.qa.yaml` (matching `infra/compose.prod.yaml`). With `api-gateway:8080`
     as upstream, also set `RATE_LIMIT_ENABLED: "false"` in `core-api` and `gps-gateway` (`FTW-318`),
     otherwise each request is counted twice.
   - Disable `module.api` in Terraform (`count = 0` or remove `internal_listener_arn` wiring) and
     apply so API traffic returns through ALB -> Caddy -> `api-gateway` without downtime.

### 9.7 Web app and customer page from S3 (FTW-337)

1. Apply `envs/qa` and replace the replicas one by one ([terraform.md](terraform.md)), so they get the new `fleetpulse-sync`.
2. On a replica, `journalctl -u fleetpulse-sync` must show `fleet-app published` and `customer-page published`.
3. From a replica, `curl -s -o /dev/null -w '%{http_code}\n' https://<bucket>.s3.us-east-1.amazonaws.com/app/index.html`
   must answer `200`. From your computer it must answer `403`.
4. Add `FRONTEND_SOURCE = "s3"` to `extra_env`, keep its other values, and apply. `COMPOSE_PROFILES` must have
   `customer` (PROD does not have it yet), or `/track/` answers `404`. The next sync uses it.
5. Check `/app/`, a refresh on an inner page, the sign-in, the live map and a customer link.
6. **Go back:** set `FRONTEND_SOURCE = "containers"` and apply. Try it once in QA.

---

## 10. Troubleshooting

| Symptom | Likely cause | Action |
| --- | --- | --- |
| `docker compose` stops with `Define X in .env` | required variable missing | add it to `.env`, re-run `config -q` |
| Caddy cannot issue the certificate | DNS proxied by Cloudflare or port 80 closed | set the record to DNS-only; check the security group |
| `502` from Caddy | upstream not healthy yet | `docker compose ps`, then `logs core-api` / `logs api-gateway` |
| Login loops or `invalid_redirect_uri` | callback missing in Keycloak | add `https://<host>/app/callback` to `fleetpulse-web` |
| `core-api` exits at start | `CORS_ALLOWED_ORIGINS` empty or wrong `PUBLIC_HOSTNAME` | fix `.env`; the app refuses to start without it |
| GPS data never arrives | 5023 blocked for the device network | add the operator CIDR to `gps_cidr_blocks` and re-apply |
| `terraform init` cannot reach the bucket | wrong account/profile or missing state bucket | `aws sts get-caller-identity`, recreate the bucket (section 4) |
| Every private API route answers `401`, even with a valid token | 1) The API Gateway JWT authorizer fetches the Keycloak JWKS from the public issuer (`https://<host>/auth/realms/fleetpulse`); if Keycloak is down, every private route fails closed. 2) Cloudflare blocks the JWT authorizer request to the OIDC discovery/JWKS endpoint with `403` | Restore Keycloak first or verify Cloudflare allows the JWT authorizer to reach `https://<host>/auth/realms/fleetpulse/.well-known/openid-configuration`, then retry; see `docs/specs/FTW-207.md` 3.6 |
| The same `401`, but Keycloak works | The token does not have the audience of its client | Section 9.6, step 1 |

---

## 11. References

- `docs/devops/terraform.md` — Terraform layout, variables, cost, scope.
- `docs/devops/ci-cd.md` — GitHub secrets, environments and the automated deploy.
- `docs/devops/manual-deploy.md` — image build/promotion, rollback, Keycloak redirect.
- `docs/devops/6.2-infrastructure.md` — target AWS architecture (ALB/NLB, managed data).
- `docs/specs/FTW-40.md` — scope, contract and acceptance criteria of this deployment.
- `infra/terraform/modules/{network,compute,data}` — the resources this runbook creates.
