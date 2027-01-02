# 6.2 Terraform (FTW-48)

Confluence page 6.2. This file documents the Terraform code under
`infra/terraform/`: the architecture it builds, how to run it, the manual
steps, the AWS Learner Lab constraints and the cost.

## 1. Architecture

One VPC and one Application Load Balancer shared by QA and PROD; each
environment has its own data tier, configuration and replicas. A request
follows this path:

```
browser ──HTTPS──> ALB (ACM *.fleetpulse.systems, us-east-1)
                    ├─ host grupo1qa.programacionwebuce.net -> tg QA   -> ASG QA   (1-3 EC2, one per AZ)
                    ├─ host fleetpulse.systems           -> tg PROD -> ASG PROD (1-3 EC2, one per AZ)
                    ├─ host www.fleetpulse.systems       -> 301 to fleetpulse.systems
                    └─ anything else                     -> 404
API Gateway (QA) ──VPC Link──> ALB :8080 ──> tg QA (/api/*, /assistant/*, FTW-209)
GS10G ──TCP 5023──> gps.fleetpulse.systems (DNS only) ──> Elastic IP of the environment ──> gps-gateway

each EC2 replica: Caddy :80 -> Keycloak, api-gateway, core-api, gps-gateway,
                  assistant, n8n, fleet-app (infra/compose.<env>.yaml + compose.aws.yaml)
shared state per environment:
                  RDS PostgreSQL 16 (+ pgvector, keycloak database)
                  ElastiCache Redis 7 (TLS + AUTH)
                  SQS vector-sync + DLQ (maxReceiveCount 3)
                  DynamoDB fleetpulse-<env>-command-audit
                  MongoDB 8 on its own EC2 + EBS (mongo_mode = ec2, default) or Atlas
```

| Layer | QA | PROD |
| --- | --- | --- |
| Hostname | `grupo1qa.programacionwebuce.net` | `fleetpulse.systems` (`www` redirects) |
| Branch deployed | `test` | `main` |
| Images (public Docker Hub) | `bnsampedro/fleetpulsebackend:<svc>-qa`, `bnsampedro/fleetpulsefrontend:fleet-app-qa` | `bnsampedro/fleetpulsebackend:<svc>-prod`, `bnsampedro/fleetpulsefrontend:fleet-app-prod` |
| Replicas | `replicas` (default 3) × `t3.medium` | same |
| RDS | `db.t3.micro`, Single-AZ | `db.t3.micro`, Single-AZ (`db_multi_az` for HA) |
| ElastiCache | 1 node `cache.t3.micro` | 1 node (`redis_replicas` > 0 for failover) |
| DynamoDB PITR | off | on |

The replicas are stateless: everything that must survive a replica lives in
RDS, ElastiCache, MongoDB, SQS or DynamoDB, so the ALB can send any request to
any replica. Keycloak runs on every replica with a local cache; user sessions
persist in PostgreSQL and ALB stickiness keeps a browser on one replica during
the login flow.

### Network

`10.20.0.0/16`, three AZs:

| Tier | Subnets | Route | Holds |
| --- | --- | --- | --- |
| public | `10.20.0.0/24`, `.1.0/24`, `.2.0/24` | Internet Gateway | ALB, EC2 replicas |
| data | `10.20.20.0/24`, `.21.0/24`, `.22.0/24` | none (VPC only) | RDS, ElastiCache |

Gateway endpoints for S3 and DynamoDB keep that traffic inside AWS. There is
**no NAT gateway** (about 33 USD a month): the replicas sit in public subnets
with a public IP, and their security group accepts port 80 from the ALB
security group and port 5023 from the GPS trackers, and nothing else.

| Security group | Inbound |
| --- | --- |
| `fleetpulse-alb` | 80, 443 from `0.0.0.0/0`; 8080 from the VPC Link of API Gateway only |
| `fleetpulse-<env>-ec2` | 80 from `fleetpulse-alb` only; 5023 (GS10G, raw TCP) from `0.0.0.0/0` |
| `fleetpulse-<env>-data` | 5432 and 6379 from `fleetpulse-<env>-ec2` only |

QA replicas cannot reach PROD data and vice versa.

### Deploy path

There are no AWS credentials in CI. Every replica runs
`/usr/local/bin/fleetpulse-sync` from a systemd timer every 5 minutes, which:

1. `git fetch` + `reset --hard` to the head of its branch (`test` or `main`),
   from the public repository;
2. rebuilds `/opt/fleetpulse/.env` from every SSM parameter under
   `/fleetpulse/<env>/env/` (the parameter name is the variable name);
3. logs in to Docker Hub with `/fleetpulse/<env>/dockerhub/{USERNAME,TOKEN}` only when a token is set (the repositories are public);
4. on first run, and when `infra/db/postgres/` changes, creates the missing databases on
   RDS, runs every `upgrade-*.sql` in name order if the database has data, and then
   `schema.sql`. Every file must be safe to run more than once;
5. `docker compose pull` and `up -d` with `compose.<env>.yaml` + `compose.aws.yaml`;
6. takes the Elastic IP of the GPS trackers when no other replica has it.

So a merge to `test` builds the `<svc>-qa` images (`deploy.yml`) and the QA
replicas pick them up within 5 minutes; merging `test` into `main` does the
same for PROD. The bootstrap log is `/var/log/fleetpulse-bootstrap.log`; the
sync log is `journalctl -u fleetpulse-sync`.

## 2. Layout

```
infra/terraform/
├── backend.hcl.example     # S3 + DynamoDB lock; the key is passed per root
├── bootstrap/              # state bucket + lock table (local state, run once)
├── envs/
│   ├── shared/             # VPC, ALB, listeners, ACM lookup  -> key fleetpulse/shared/...
│   ├── qa/                 # module "environment", env = qa   -> key fleetpulse/qa/...
│   └── prod/               # module "environment", env = prod -> key fleetpulse/prod/...
└── modules/
    ├── api/                # HTTP API, JWT authorizer, CORS + OPTIONS preflight, VPC Link + SG, routes and throttling (FTW-206/207; QA only until FTW-208)
    ├── jobs/               # EventBridge rule that starts the jobs of core-api (FTW-216; QA only)
    ├── network/            # VPC, 3 public + 3 data subnets, IGW, endpoints, sg-alb
    ├── alb/                # ALB, :80 -> 301, :443 with 404 default, :8080 for the VPC Link (FTW-209)
    └── environment/        # data.tf: SGs, RDS, ElastiCache, SQS, DynamoDB
                            # mongo.tf: MongoDB EC2 + EBS volume + sg-mongo (mongo_mode = ec2)
                            # ssm.tf: /fleetpulse/<env>/ parameters and generated secrets
                            # frontend.tf: S3 bucket of the web app and the customer page (FTW-337)
                            # compute.tf: target group, host rules, launch template, ASG
                            # user_data.sh.tftpl: replica bootstrap + fleetpulse-sync
```

One directory per root, not workspaces: each root has its own state, so a
mistake in QA cannot touch PROD, and the shared layer changes rarely.

## 3. AWS Learner Lab constraints

The account is an AWS Academy Learner Lab (role `voclabs`). The code works
around what its policies deny:

| Denied | Consequence in this code |
| --- | --- |
| `iam:CreateRole`, OIDC providers | Replicas use the existing `LabInstanceProfile` (`instance_profile_name`); no GitHub OIDC role, so CI does not call AWS and the replicas pull instead (section 1). API Gateway access logs are not configured yet (FTW-206): not tried in the lab account. |
| CloudFront | The replicas behind the ALB serve the frontends, from their containers or from S3 through Caddy (FTW-337). |
| `s3:GetBucketObjectLockConfiguration` (SCP) | `aws_s3_bucket` cannot be used; `bootstrap/` (state) and `modules/environment/frontend.tf` create their buckets with the AWS CLI. |
| `autoscaling:StartInstanceRefresh` (SCP) | No `instance_refresh`. Image and `.env` changes need no new instance; after a launch template change, terminate the replicas one at a time with `aws autoscaling terminate-instance-in-auto-scaling-group --no-should-decrement-desired-capacity --instance-id <id>` and the ASG relaunches them. |

Learner Lab credentials expire with the lab session: export fresh ones before
every `terraform` run. On a regular AWS account, swap `LabInstanceProfile` for
a role scoped to `/fleetpulse/<env>/*`, the environment's queue and table.

## 4. Running it

### 4.1 Safe checks (no credentials)

```bash
terraform fmt -check -recursive infra/terraform
cd infra/terraform/envs/qa && terraform init -backend=false && terraform validate
```

### 4.2 First deployment (in this order)

```bash
# 1. state bucket + lock table (once per account)
cd infra/terraform/bootstrap
terraform init && terraform apply

# 2. backend config (git-ignored)
cd .. && cp backend.hcl.example backend.hcl        # set the bucket name from step 1

# 3. shared layer
cd envs/shared
terraform init -backend-config=../../backend.hcl -backend-config="key=fleetpulse/shared/terraform.tfstate"
terraform apply

# 4. each environment (copy terraform.tfvars.example -> terraform.tfvars and set state_bucket)
cd ../qa
terraform init -backend-config=../../backend.hcl -backend-config="key=fleetpulse/qa/terraform.tfstate"
terraform apply
# same in ../prod with key fleetpulse/prod/terraform.tfstate
```

### 4.3 Manual steps after `apply`

1. **DNS at Cloudflare.** `<alb_dns_name>` is `terraform output alb_dns_name` of
   `envs/shared` and `<gps_public_ip>` is `terraform output gps_public_ip` of `envs/qa`:

   | Host | Type | Value | Proxy |
   | --- | --- | --- | --- |
   | `@` | CNAME | `<alb_dns_name>` | Proxied |
   | `www` | CNAME | `<alb_dns_name>` | Proxied |
   | `qa` | CNAME | `<alb_dns_name>` | Proxied |
   | `gps` | A | `<gps_public_ip>` | DNS only: the proxy does not carry raw TCP |

2. **MongoDB.** With the default `mongo_mode = "ec2"` nothing is manual:
   Terraform creates one MongoDB instance per environment (`mongo:8.0.38` on
   a fixed private IP, `10.20.0.10` QA / `10.20.0.11` PROD, data on a separate
   encrypted EBS volume, port 27017 open only to that environment's replicas),
   runs `infra/db/mongo/10-init-mongo.js` and `20-init-users.js` on first boot, and
   writes `MONGODB_URI` (application user) to SSM. An existing database gets the FTW-194 unique
   point index with `mongosh "<root uri>" --file infra/db/mongo/upgrade-ftw-194.js`. It is a single
   instance, not a replica set. To use MongoDB Atlas instead, set in `terraform.tfvars`:

   ```hcl
   mongo_mode        = "atlas"
   atlas_mongodb_uri = "mongodb+srv://<user>:<password>@<cluster>.mongodb.net/fleetpulse?retryWrites=true&w=majority"
   ```

   and allow `0.0.0.0/0` in the Atlas IP access list (replicas get new public
   IPs when they are replaced). The Docker Hub token is optional because the
   image repositories are public:

   ```bash
   aws ssm put-parameter --overwrite --type SecureString \
     --name /fleetpulse/qa/dockerhub/TOKEN --value '<Docker Hub read-only access token>'
   ```

3. **Images.** `deploy.yml` pushes every image that has a Dockerfile: backend
   services to `bnsampedro/fleetpulsebackend` and the fleet app to
   `bnsampedro/fleetpulsefrontend`, all with the moving tags `<svc>-qa` /
   `<svc>-prod` (the fleet app is `fleet-app-qa` / `fleet-app-prod`). Nothing is
   pushed by hand any more; the replicas' `fleetpulse-sync` timer pulls those
   tags every 5 minutes.

4. When the replicas are healthy, set `asg_health_check_type = "ELB"` so an
   unhealthy replica gets replaced, and `replicas = 3` for one per AZ.

### 4.4 Variables (envs/qa, envs/prod)

| Name | Default | Meaning |
| --- | --- | --- |
| `state_bucket` | *required* | Same bucket as `backend.hcl` (reads the shared state) |
| `replicas` | `3` | EC2 replicas (min = max = desired) |
| `instance_type` | `t3.medium` | The full stack needs about 4 GB |
| `asg_health_check_type` | `EC2` | `ELB` once the images exist and the replicas are healthy |
| `mongo_mode` | `ec2` | `ec2` (MongoDB instance per env) or `atlas` (`atlas_mongodb_uri`) |
| `git_branch` | `test` / `main` | Branch the replicas deploy |
| `images` | `<svc>-qa` / `<svc>-prod` moving tags | Image variables for compose |
| `db_instance_class`, `db_multi_az` | `db.t3.micro`, `false` | RDS size and standby |
| `redis_node_type`, `redis_replicas` | `cache.t3.micro`, `0` | ElastiCache size and failover |
| `deletion_protection` | `false` | RDS protection + final snapshot (on for a real account) |
| `api_jwt_issuer` | `https://grupo1qa.programacionwebuce.net/auth/realms/fleetpulse` (QA) | Keycloak issuer URL for API Gateway JWT authorizer (QA only until FTW-208) |
| `api_jwt_audiences` | `["fleetpulse-web", "fleetpulse-app", "fleetpulse-scheduler"]` (QA) | Accepted JWT audiences for API Gateway (QA only until FTW-208) |
| `api_cors_allowed_origins` | QA web, Tauri and localhost origins (QA) | Browser origins allowed by the API Gateway CORS configuration; the proof of each one is in `docs/specs/FTW-207.md` 3.2 (QA only until FTW-208) |

### 4.5 Secrets

No secret is in the repository. Terraform generates the PostgreSQL, Redis,
Keycloak admin, Keycloak backend client, n8n and MongoDB secrets
(`random_password`) and stores them as `SecureString` parameters under
`/fleetpulse/<env>/env/` (MongoDB root and application passwords under
`/fleetpulse/<env>/mongo/`).
They are also in the Terraform state, which lives in the private,
KMS-encrypted, versioned state bucket. Read one with
`aws ssm get-parameter --with-decryption --name /fleetpulse/qa/env/KEYCLOAK_ADMIN_PASSWORD`.

## 5. Cost (us-east-1, on-demand)

| Item | Unit price | 1 replica per env | 3 replicas per env |
| --- | --- | --- | --- |
| EC2 `t3.medium` | 0.0416 $/h | 2 × → 0.083 $/h | 6 × → 0.25 $/h |
| Public IPv4 (replicas + ALB) | 0.005 $/h each | ~0.025 $/h | ~0.045 $/h |
| ALB | ~0.0225 $/h + LCU | 0.0225 $/h | 0.0225 $/h |
| RDS `db.t3.micro` × 2 | ~0.018 $/h | 0.036 $/h | 0.036 $/h |
| ElastiCache `cache.t3.micro` × 2 | ~0.017 $/h | 0.034 $/h | 0.034 $/h |
| MongoDB `t3.micro` × 2 + public IPv4 + 2 × 10 GB EBS | ~0.0104 $/h | ~0.035 $/h | ~0.035 $/h |
| SQS, DynamoDB, SSM, S3 state | — | ~0 | ~0 |
| **Total** | | **~0.24 $/h (~5.6 $/day)** | **~0.43 $/h (~10.2 $/day)** |

With a 50 USD Learner Lab credit, keep `replicas = 1` while developing, scale
to 3 for the demo, and `terraform destroy` envs/prod and envs/qa (then shared)
when the environment is not needed. The Learner Lab stops EC2 instances when
the session ends (MongoDB data stays on its EBS volume), but RDS, ElastiCache
and the ALB keep billing.

## 6. References

- Confluence 6.2 — infrastructure plan.
- ADR-004 (one store per kind of data), ADR-012/ADR-025 (command audit).
- `infra/db/dynamodb/command-audit-table.json` — schema of the audit table.
- `infra/compose.aws.yaml` — compose override used by the replicas.
- Terraform AWS provider: https://registry.terraform.io/providers/hashicorp/aws
