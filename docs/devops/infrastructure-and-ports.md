# Infrastructure and ports (QA and PROD)

What the code deploys **today** on AWS for QA and PROD, so anyone on the team can
debug an environment. Written on 2026-12-23 from the files in this repository only:
**nobody checked AWS** (see [Not verified](#8-not-verified)). Every port and rule
below cites its source file and line. No secrets, account IDs or private IP
addresses appear here.

Older documents:

- [6.2-infrastructure.md](6.2-infrastructure.md) is the **old target design**
  (ECS Fargate, NLB, Atlas PrivateLink). It is not what runs.
- [aws-deploy-runbook.md](aws-deploy-runbook.md) section 1 describes a **previous
  topology** (single EC2 host, Caddy with TLS, no ALB). Its sections 8-10 (manual
  compose deploy, validation, troubleshooting) are still valid for debugging with
  `compose.<env>.yaml` alone.
- [terraform.md](terraform.md) matches the current code in most parts; the
  differences are listed in [Conflicts](#7-conflicts-between-files).

## 1. Which compose files each environment uses

The replicas decide this in their bootstrap script
(`infra/terraform/modules/environment/user_data.sh.tftpl:123`):

```
docker compose --env-file /opt/fleetpulse/.env \
  -f infra/compose.<env>.yaml -f infra/compose.aws.yaml
```

| Where | Compose files | Data services |
| --- | --- | --- |
| QA replicas (AWS) | `infra/compose.qa.yaml` + `infra/compose.aws.yaml` | RDS, ElastiCache, MongoDB on its own EC2 (or Atlas) |
| PROD replicas (AWS) | `infra/compose.prod.yaml` + `infra/compose.aws.yaml` | same as QA |
| Any host, manual debug | `infra/compose.qa.yaml` or `compose.prod.yaml` alone (runbook section 8) | local `postgres`, `mongodb`, `redis` containers |
| Local development | `infra/compose.yaml` only — **never deploy with it** (runbook lines 10-12) | local containers + DynamoDB Local |

`compose.aws.yaml` is the overlay that turns the stack into replicas: it moves
`postgres`, `mongodb` and `redis` to the `local-data` profile so they do not run
(`compose.aws.yaml:35-42`), points the services at the managed endpoints from
`.env` (`compose.aws.yaml:22-32`), and reduces Caddy to plain HTTP `:80` because
the ALB ends TLS (`compose.aws.yaml:139-142`).

## 2. High-level diagram

```mermaid
flowchart TB
    USERS["Users<br/>browser (fleet app, landing, customer page), Tauri desktop app"]
    TRACKERS["GPS trackers<br/>GT06 / GS10G, raw TCP, no TLS"]

    USERS -->|"HTTPS"| CF["Cloudflare<br/>TLS for fleetpulse.systems,<br/>proxy for the course hosts"]

    subgraph AWS["AWS account, one VPC, us-east-1"]
        ALB["ALB fleetpulse-alb<br/>:443 with ACM *.fleetpulse.systems, default 404<br/>:80 redirects to :443, except course hosts"]

        subgraph REPLICA["One EC2 replica per AZ (the QA and PROD ASGs have the same shape)"]
            CADDY["Caddy :80<br/>routes by path (infra/Caddyfile)"]
            GW["api-gateway :8080<br/>JWT, rate limits, /api /ws /assistant"]
            KC["Keycloak :8080<br/>served under /auth"]
            CORE["core-api :8081"]
            GPSGW["gps-gateway<br/>:8082 HTTP, :5023 TCP"]
            ASST["assistant :8080"]
            APP["fleet-app :4173"]
            LAND["landing :4321"]
            CMS["cms (Strapi) :1337"]
            N8N["n8n :5678<br/>loopback only"]
            CUST["customer-page :4174<br/>profile not enabled"]
        end

        RDS[("RDS PostgreSQL 16<br/>:5432")]
        REDIS[("ElastiCache Redis 7<br/>:6379")]
        MONGO[("MongoDB 8 on its own EC2<br/>:27017")]
        DDB[("DynamoDB<br/>command audit")]
        SQS[("SQS vector-sync + DLQ")]
    end

    GPSIP["Elastic IP<br/>one replica takes it (fleetpulse-sync)"]

    CF -->|"course hosts: HTTP :80<br/>fleetpulse.systems: HTTPS :443"| ALB
    ALB -->|"host rule to target group :80,<br/>health check /actuator/health"| CADDY

    CADDY -->|"/app/*"| APP
    CADDY -->|"/auth/realms/* and /auth/resources/*"| KC
    CADDY -->|"/api/* /ws* (QA)"| CORE
    CADDY -->|"/api/osmand* /api/v1/tracker/* (QA)"| GPSGW
    CADDY -->|"/assistant/* /api/docs /actuator/health<br/>PROD: also /api/* and /ws*"| GW
    CADDY -.->|"/track/* answers 502: profile off"| CUST
    CADDY -->|"fallback"| LAND
    LAND -->|"CMS_URL"| CMS
    GW --> CORE
    GW --> GPSGW
    GW --> ASST
    GW --> KC

    TRACKERS -->|"TCP :5023"| GPSIP
    GPSIP --> GPSGW

    CORE --> RDS
    CORE --> REDIS
    CORE --> MONGO
    CORE --> DDB
    CORE -.->|"webhook"| N8N
    GPSGW --> RDS
    GPSGW --> MONGO
    GPSGW --> REDIS
    KC --> RDS
    ASST --> RDS
    CMS --> RDS
    N8N --> RDS
    GW --> REDIS
```

Path of a web request: Cloudflare -> ALB (host header rule) -> target group :80 ->
Caddy on one replica -> the matching container. Path of a GPS packet: tracker ->
TCP :5023 on the Elastic IP -> gps-gateway on whichever replica took the EIP.

## 3. Low-level diagram (QA vs PROD)

```mermaid
flowchart TB
    subgraph VPC["VPC fleetpulse (var.vpc_cidr, 3 AZs, IGW, gateway endpoints S3 + DynamoDB, no NAT)"]
        subgraph SHARED["Shared layer (envs/shared) - exists once for QA and PROD"]
            ALB["ALB fleetpulse-alb<br/>listeners :80 and :443 (ACM)<br/>target group :80, health /actuator/health,<br/>stickiness lb_cookie 86400 s"]
            SGA["sg-alb<br/>in: 80 + 443 from Cloudflare ranges only<br/>out: to the VPC"]
        end

        subgraph QA["QA (envs/qa) - branch test, listener priority 20"]
            direction TB
            subgraph REPQ["ASG fleetpulse-qa-replicas<br/>3 x t3.medium (var replicas), AL2023<br/>root 30 GB gp3 unencrypted, IMDSv2, LabInstanceProfile"]
                CQ["On each replica: compose.qa.yaml + compose.aws.yaml<br/>published: caddy :80, gps-gateway :5023<br/>loopback: n8n 127.0.0.1:5678<br/>internal: keycloak, api-gateway, core-api, assistant,<br/>fleet-app, cms + landing (profile web)<br/>postgres, mongodb, redis: local-data profile, not started"]
            end
            SGEQ["sg-ec2-qa<br/>in: 80 from sg-alb, 5023 from 0.0.0.0/0<br/>out: all"]
            SGDAQ["sg-data-qa<br/>in: 5432 + 6379 from sg-ec2-qa only<br/>out: not declared (AWS default allow all)"]
            RDSQ[("RDS fleetpulse-qa-pg<br/>postgres 16 + pgvector, db.t3.micro,<br/>Single-AZ, 20 GB gp3, encrypted<br/>dbs: fleetpulse, keycloak, fleetpulse_cms, n8n")]
            ECQ[("ElastiCache fleetpulse-qa-redis<br/>redis 7.1, cache.t3.micro x1,<br/>TLS in transit + AUTH token")]
            SQSQ[("SQS fleetpulse-qa-vector-sync<br/>+ DLQ, maxReceiveCount 3")]
            DDBQ[("DynamoDB fleetpulse-qa-command-audit<br/>PAY_PER_REQUEST, PITR off")]
            MOQ["EC2 fleetpulse-qa-mongo<br/>t3.micro, AL2023, root 30 GB gp3<br/>docker run mongo:8.0.38 on host port 27017<br/>fixed private IP, first public subnet (offset .10)"]
            SGMQ["sg-mongo-qa<br/>in: 27017 from sg-ec2-qa only<br/>out: all"]
            EBSQ[("EBS 10 GB gp3 unencrypted<br/>XFS, mounted /data (/data/mongo)")]
            EIPQ["Elastic IP fleetpulse-qa-gps<br/>taken by one replica"]
        end

        subgraph PRD["PROD (envs/prod) - branch main, listener priority 10"]
            direction TB
            subgraph REPP["ASG fleetpulse-prod-replicas<br/>3 x t3.medium, AL2023<br/>root 30 GB gp3 unencrypted, IMDSv2"]
                CP["On each replica: compose.prod.yaml + compose.aws.yaml<br/>same services as QA, bigger limits<br/>2 CPU / 2 GB for db-backed services (QA 1 / 1G)<br/>logs 20m x5 (QA 10m x3), Redis maxmemory 768mb (QA 192mb)"]
            end
            SGEP["sg-ec2-prod<br/>in: 80 from sg-alb, 5023 from 0.0.0.0/0<br/>out: all"]
            SGDPR["sg-data-prod<br/>in: 5432 + 6379 from sg-ec2-prod only"]
            RDSP[("RDS fleetpulse-prod-pg<br/>db.t3.micro, Single-AZ")]
            ECP[("ElastiCache fleetpulse-prod-redis<br/>cache.t3.micro x1")]
            SQSP[("SQS fleetpulse-prod-vector-sync + DLQ")]
            DDBP[("DynamoDB fleetpulse-prod-command-audit<br/>PITR on")]
            MOP["EC2 fleetpulse-prod-mongo<br/>t3.micro, mongo:8.0.38<br/>fixed private IP (offset .11)<br/>data EBS encrypted (QA does not)"]
            SGMP["sg-mongo-prod<br/>in: 27017 from sg-ec2-prod only"]
            EBSP[("EBS 10 GB gp3 encrypted<br/>mounted /data")]
            EIPP["Elastic IP fleetpulse-prod-gps"]
        end
    end

    ALB --- SGA
    ALB -->|"host rules"| REPQ
    ALB -->|"host rules"| REPP
    SGEQ -.-> REPQ
    SGEP -.-> REPP
    REPQ -->|"5432, 6379 via sg-data"| RDSQ
    REPP -->|"5432, 6379 via sg-data"| RDSP
    SGDAQ -.-> RDSQ
    SGDPR -.-> RDSP
    REPQ -->|"6379 via sg-data"| ECQ
    REPP -->|"6379 via sg-data"| ECP
    REPQ -->|"27017 via sg-mongo"| MOQ
    REPP -->|"27017 via sg-mongo"| MOP
    SGMQ -.-> MOQ
    SGMP -.-> MOP
    MOQ --- EBSQ
    MOP --- EBSP
    REPQ --> DDBQ
    REPP --> DDBP
    EIPQ --> REPQ
    EIPP --> REPP
```

QA and PROD never share a security group: the QA replicas can only reach the QA
data tier and vice versa (`modules/environment/data.tf:11-14`).

## 4. Ports

### 4.1 Containers on the replicas (QA and PROD, AWS topology)

"Host port" is what `docker compose` publishes on the replica. `expose:` publishes
nothing on the host; it only documents the port inside the Docker network
(runbook lines 59-61).

| Service | Container port | Host port on the replica | Public or private | Who calls it | Source (file:line) |
| --- | --- | --- | --- | --- | --- |
| caddy | 80 (admin API 2019 internal, not published) | `80:80` (overlay) | private: only from the ALB (sg-ec2 in 80 from sg-alb) | ALB target group | `compose.aws.yaml:141-142`; single-host variant also `443:443`, `443:443/udp`: `compose.qa.yaml:509-512`, `compose.prod.yaml:507-510` |
| gps-gateway | 5023 TCP (`GPS_TCP_PORT`) | `${GPS_TCP_BIND_ADDRESS:-0.0.0.0}:5023:5023` | public: sg-ec2 in 5023 from `0.0.0.0/0`, reached via the instance public IP or the GPS EIP | GPS trackers | `compose.qa.yaml:244-245`, `compose.prod.yaml:242-243`; `GPS_TCP_PORT`: `compose.qa.yaml:242`, `compose.prod.yaml:240`, `compose.aws.yaml:90`; bind default: `infra/.env.example:75` |
| gps-gateway | 8082 HTTP | none (`expose` only) | private | QA: Caddy (`/api/osmand*`, `/api/v1/tracker/*`); PROD: api-gateway (`GPS_GATEWAY_UPSTREAM`) | `compose.qa.yaml:246-247`, `compose.prod.yaml:244-245`; upstream: `compose.qa.yaml:280`, `compose.prod.yaml:278` |
| n8n | 5678 (`N8N_PORT`) | `127.0.0.1:5678:5678` | private: loopback only, reach it with SSM port forwarding | core-api webhook; humans via SSM | `compose.aws.yaml:126-127`; `compose.qa.yaml:359`, `compose.prod.yaml:357` |
| keycloak | 8080 HTTP (path `/auth`), 9000 health | none (`expose` only) | private | Caddy (`/auth/realms/*`, `/auth/resources/*`); core-api and api-gateway fetch the JWK set | `compose.qa.yaml:137-139`, `compose.prod.yaml:136-138`; routes: `Caddyfile:53-56`; JWK: `compose.qa.yaml:176`, `compose.prod.yaml:175` |
| core-api | 8081 | none (`expose` only) | private | QA: Caddy (`/api/*`, `/ws*`); PROD: api-gateway (`CORE_API_URI`) | `compose.qa.yaml:194-195`, `compose.prod.yaml:193-194`; upstream: `compose.qa.yaml:279`, `compose.prod.yaml:277` |
| api-gateway | 8080 | none (`expose` only) | private | Caddy (`/assistant/*`, `/api/docs`, `/actuator/health`; PROD also `/api/*` and `/ws*`, until FTW-208) | `compose.qa.yaml:291-292`, `compose.prod.yaml:289-290`; routes: `Caddyfile:49-51`, `Caddyfile:75-91` |
| assistant | 8080 | none (`expose` only) | private | api-gateway (`ASSISTANT_URI`) | `compose.qa.yaml:342-343`, `compose.prod.yaml:340-341`; upstream: `compose.qa.yaml:281`, `compose.prod.yaml:279` |
| fleet-app | 4173 | none (`expose` only) | private | Caddy (`/app/*`) | `compose.qa.yaml:460-461`, `compose.prod.yaml:458-459`; route: `Caddyfile:93-99` |
| cms | 1337 | none (`expose` only) | private | landing (`CMS_URL`) | `compose.qa.yaml:414-415`, `compose.prod.yaml:412-413`; caller: `compose.qa.yaml:434`, `compose.prod.yaml:432` |
| landing | 4321 (`PORT` env) | none (`expose` only) | private | Caddy (fallback = every path not matched above) | `compose.qa.yaml:433`, `compose.qa.yaml:437-438`, `compose.prod.yaml:431`, `compose.prod.yaml:435-436`; route: `Caddyfile:101-105` |
| customer-page | 4174 | none — **not running**: profile `customer` is not in `COMPOSE_PROFILES` | private | Caddy would call it for `/track/*`, `/assets/*`, `/config.json` (answers 502 until the profile is enabled) | `compose.qa.yaml:487-488`, `compose.prod.yaml:485-486`; profiles: `qa/variables.tf:56-60`, `prod/variables.tf:54-59`; route: `Caddyfile:63-67` |
| postgres | 5432 | **not started on replicas** (`local-data` profile) — RDS replaces it | — | — | `compose.aws.yaml:35-36`; single-host port: `compose.qa.yaml:35-36`, `compose.prod.yaml:34-35` |
| mongodb | 27017 | **not started on replicas** — the MongoDB EC2 instance (or Atlas) replaces it | — | — | `compose.aws.yaml:38-39`; single-host port: `compose.qa.yaml:65-66`, `compose.prod.yaml:64-65` |
| redis | 6379 | **not started on replicas** — ElastiCache replaces it | — | — | `compose.aws.yaml:41-42`; single-host port: `compose.qa.yaml:100-101`, `compose.prod.yaml:99-100` |

Profiles: `cms` and `landing` belong to profile `web`, which both environments
enable with `COMPOSE_PROFILES=web` in `extra_env` (`qa/variables.tf:56-60`,
`prod/variables.tf:54-59`). `customer-page` belongs to profile `customer`, which
nobody enables.

### 4.2 Data tier

| Service | Port | Where it runs | Public or private | Who calls it | Source (file:line) |
| --- | --- | --- | --- | --- | --- |
| RDS PostgreSQL 16 (pgvector) | 5432 (default) | data subnets, `publicly_accessible = false` | private: sg-data in 5432 from sg-ec2 only | core-api, gps-gateway, keycloak, assistant, cms, n8n | `data.tf:96-127` (line 113); rule: `data.tf:67-76`; hosts: `compose.qa.yaml:163`, `compose.aws.yaml:30`; DB bootstrap: `user_data.sh.tftpl:87-102` |
| ElastiCache Redis 7.1 | 6379 | data subnets, TLS in transit + AUTH | private: sg-data in 6379 from sg-ec2 only | api-gateway, core-api, gps-gateway (rate limits, live state) | `data.tf:144-167` (port line 151); rule: `data.tf:67-76`; hosts: `compose.aws.yaml:23-27`, `ssm.tf:61` |
| MongoDB 8 (mongo_mode = ec2, default) | container 27017, host 27017 on its own EC2 | public subnet (to pull the image), fixed private IP | private: sg-mongo in 27017 from sg-ec2 only | core-api and gps-gateway via `MONGODB_URI` | `docker run -p 27017:27017`: `mongo_user_data.sh.tftpl:51-62`; S3 backup: `64-70`; rule: `mongo.tf:75-84`; URI: `ssm.tf:129-137`; IP: `mongo.tf:22-23` |
| SQS vector-sync + DLQ | HTTPS API | AWS | private (replica egress is open, but the queue is account-scoped) | nobody yet: core-api receives `SQS_VECTOR_SYNC_URL`, but no code reads it | `data.tf:173-188`; URL in `.env`: `ssm.tf:66` |
| DynamoDB command audit | HTTPS API | AWS | private, via the VPC gateway endpoint | core-api | `data.tf:195-243`; endpoint: `network/main.tf:92-101`; table name: `ssm.tf:65` |

### 4.3 ALB and routing

| Element | Port / rule | Public or private | Who calls it | Source (file:line) |
| --- | --- | --- | --- | --- |
| ALB listener HTTP | :80 -> 301 to :443 | public via Cloudflare only | Cloudflare | `alb/main.tf:21-35` |
| ALB listener HTTP, course hosts | :80 forwarded to the target group (no redirect), because the course Cloudflare calls the ALB over HTTP (FTW-227) | public via Cloudflare only | Cloudflare | `compute.tf:88-115`; hosts: `qa/main.tf:66`, `prod/main.tf:65` |
| ALB listener HTTPS | :443, ACM cert for `fleetpulse.systems` + `*.fleetpulse.systems`, default action 404 | public | Cloudflare -> browsers/apps | `alb/main.tf:37-53`; cert lookup: `shared/main.tf:39-43` |
| ALB listener internal | :8080 HTTP for the API Gateway VPC Link (FTW-209), default action 404. QA rule without a host: `/api/*` and `/assistant/*` -> QA target group | private: sg-alb opens 8080 only to the VPC Link | API Gateway of QA | `alb/main.tf:57-71`; rule: `compute.tf:140-156` |
| Host rule (forward) | host header -> environment target group; QA priority 20, PROD 10 | private | ALB | `compute.tf:72-86`; priorities: `qa/main.tf:69`, `prod/main.tf:68` |
| API-path rule | old hosts (`qa.fleetpulse.systems`, `fleetpulse.systems`): only `/api/*`, `/auth/*`, `/ws*`, `/actuator/health` are served, the rest 302 | private | ALB | `compute.tf:118-137` (paths line 137); hosts: `qa/main.tf:68`, `prod/main.tf:67` |
| Redirect rule | `qa.fleetpulse.systems` (QA); `fleetpulse.systems`, `www.fleetpulse.systems` (PROD) -> 302 to the environment host | private | ALB | `compute.tf:162-184`; hosts: `qa/main.tf:67`, `prod/main.tf:66` |
| Target group | :80 HTTP, health `GET /actuator/health` expecting 200, stickiness `lb_cookie` 86400 s | private | ALB | `compute.tf:37-65` |
| GPS Elastic IP | TCP 5023 from the internet to one replica | public | GPS trackers (DNS record is manual, DNS only) | `compute.tf:188-191`; taken by `user_data.sh.tftpl:151-156`; output: `environment/outputs.tf:13-16` |

### 4.4 Security group rules (all of them)

| Security group | Direction | Port / protocol | Source or destination | Source (file:line) |
| --- | --- | --- | --- | --- |
| `fleetpulse-alb` | in | 80, 443 TCP | Cloudflare IPv4 + IPv6 ranges (default, `cloudflare_only = true`) | `network/cloudflare.tf:54-74`; ports line 35; default: `network/variables.tf:28-32` |
| `fleetpulse-alb` | in | 80, 443 TCP | `0.0.0.0/0` — **only if** `cloudflare_only = false` | `network/main.tf:120-129` |
| `fleetpulse-alb` | in | 8080 TCP | the VPC Link of the QA API Gateway only | `aws_vpc_security_group_ingress_rule.alb_from_vpc_link` in `api/main.tf` |
| `fleetpulse-alb` | out | all | the VPC CIDR | `network/main.tf:131-136` |
| `fleetpulse-<env>-ec2` | in | 80 TCP | `fleetpulse-alb` only | `data.tf:29-36` |
| `fleetpulse-<env>-ec2` | in | 5023 TCP | `0.0.0.0/0` (trackers have no fixed range; gps-gateway closes unknown IMEIs) | `data.tf:39-46` |
| `fleetpulse-<env>-ec2` | out | all | `0.0.0.0/0` (Docker Hub, GitHub, Atlas, AWS APIs, data tier) | `data.tf:48-53` |
| `fleetpulse-<env>-data` | in | 5432, 6379 TCP | `fleetpulse-<env>-ec2` only | `data.tf:67-76` |
| `fleetpulse-<env>-data` | out | none declared | AWS default: allow all outbound | absence in `data.tf` (55-76) |
| `fleetpulse-<env>-mongo` | in | 27017 TCP | `fleetpulse-<env>-ec2` only | `mongo.tf:75-84` |
| `fleetpulse-<env>-mongo` | out | all | `0.0.0.0/0` (Docker Hub, GitHub, AWS APIs) | `mongo.tf:86-93` |

There is **no SSH (22) rule** anywhere in the current Terraform. Access to a
replica is SSM Session Manager (the instance profile carries
`AmazonSSMManagedInstanceCore`, `compute.tf:29-35`); the SSH steps in the runbook
section 6 do not apply as written.

## 5. QA vs PROD differences

| Aspect | QA | PROD | Source |
| --- | --- | --- | --- |
| Branch deployed | `test` | `main` | `qa/variables.tf:11-15`, `prod/variables.tf:11-15` |
| Image tags | `<svc>-qa` | `<svc>-prod` | `qa/variables.tf:39-52`, `prod/variables.tf:39-52` |
| Main host | `grupo1qa.programacionwebuce.net` | `grupo1prod.programacionwebuce.net` | `qa/main.tf:65`, `prod/main.tf:64` |
| Redirect host (302) | `qa.fleetpulse.systems` | `fleetpulse.systems`, `www.fleetpulse.systems` | `qa/main.tf:67`, `prod/main.tf:66` |
| API-path host | `qa.fleetpulse.systems` | `fleetpulse.systems` | `qa/main.tf:68`, `prod/main.tf:67` |
| Listener priority | 20 | 10 | `qa/main.tf:69`, `prod/main.tf:68` |
| Extra `.env` | `RETENTION_DAYS_OVERRIDE=14`, `COMPOSE_PROFILES=web` | `COMPOSE_PROFILES=web` | `qa/variables.tf:54-61`, `prod/variables.tf:54-59` |
| GPS retention | 14 days forced | plan-based (7/30/90) | `compose.qa.yaml:241`, `infra/.env.example:21-23` |
| DynamoDB PITR | off | on | `qa/variables.tf:88-91`, `prod/variables.tf:86-89` |
| MongoDB EBS encryption | off (default) | on | `environment/variables.tf:197-201`, `prod/main.tf:87` |
| Log rotation | 10 MB x 3 | 20 MB x 5 | `compose.qa.yaml:14-18`, `compose.prod.yaml:13-17` |
| Redis maxmemory | 192 mb | 768 mb | `compose.qa.yaml:95`, `compose.prod.yaml:94` |
| Container limits (db-backed) | 1 CPU / 1 GB | 2 CPU / 2 GB | `compose.qa.yaml` vs `compose.prod.yaml` `deploy.resources` blocks |
| CORS origins | include `http://localhost:1420` | no localhost origin | `compose.qa.yaml:179`, `compose.prod.yaml:178` |
| Sentry environment | `qa` | `production` | `compose.qa.yaml:191`, `compose.prod.yaml:190` |

Everything else (instance types, replica count, RDS/ElastiCache classes,
ports, security group rules) is the same in both environments.

## 6. How to debug

Access a replica with SSM Session Manager (no SSH port exists):
`aws ssm start-session --target <instance-id>`. On the replica, the bootstrap and
sync logs are `/var/log/fleetpulse-bootstrap.log` and
`journalctl -u fleetpulse-sync` (`terraform.md:86-88`).

1. **Web down** (the site does not load). Check the ALB target health first: if
   targets are unhealthy, log into a replica and run
   `curl localhost/actuator/health` — the ALB checks `/actuator/health`
   (`compute.tf:46-52`), and Caddy only starts once api-gateway and Keycloak are
   healthy.
   Then `docker compose ps` and `docker compose logs fleet-app` for the app
   container. If targets are healthy but the page fails, the problem is between
   Cloudflare and the ALB (DNS record or proxy mode, manual step).
2. **API 502**. A 502 from Caddy means the upstream container is down or not
   healthy yet (runbook line 580). Check `docker compose ps` on the replica, then
   `docker compose logs api-gateway` (it proxies to `core-api:8081`,
   `gps-gateway:8082`, `assistant:8080`, `compose.qa.yaml:279-281`), then
   `logs core-api`. core-api refuses to start without `CORS_ALLOWED_ORIGINS`
   (`compose.qa.yaml:177-179`).
3. **Login fails**. Check Keycloak first: from outside,
   `https://<host>/auth/realms/fleetpulse/.well-known/openid-configuration` must
   answer (route: `Caddyfile:53-56`; monitor: `6.2-infrastructure.md:124`). On the
   replica: `docker compose logs keycloak`, and confirm the realm import file was
   rendered (`user_data.sh.tftpl:104-121`) and the clients reconciled
   (`user_data.sh.tftpl:129-148` — redirect URIs). Sessions persist in the RDS
   `keycloak` database; the ALB keeps a browser on one replica during login
   (stickiness, `compute.tf:58-65`).
4. **GPS sends nothing**. The path is tracker -> EIP -> replica :5023 ->
   gps-gateway. Check in this order: (a) the DNS record for the GPS host points
   at the current EIP and is **DNS only** (manual step, `terraform.md:170`);
   (b) the EIP is associated with a running replica — one replica takes it at
   boot (`user_data.sh.tftpl:151-156`); (c) sg-ec2 allows 5023 from
   `0.0.0.0/0` (`data.tf:39-46`); (d) the container listens:
   `docker compose logs gps-gateway`, `GPS_TCP_PORT=5023` (`compose.aws.yaml:90`).
5. **Database unreachable**. Test from the replica itself: `psql`/`redis-cli`/
   `mongosh` with the values in `/opt/fleetpulse/.env` (`DB_HOST`, `REDIS_HOST`,
   `MONGODB_URI`, built from SSM: `ssm.tf:48-76`, `ssm.tf:129-137`). If a single
   host fails, check the matching security group (sg-data `data.tf:67-76`,
   sg-mongo `mongo.tf:75-84`), then the service: RDS console state, ElastiCache
   endpoint, and for MongoDB the EC2 instance plus the EBS mount
   (`mongo_user_data.sh.tftpl:20-34`). Remember the replicas do not start the stack
   while a required SSM value is still `REPLACE_ME`; `SMTP_*`, `ALERT_EMAIL_*` and
   `SENTRY_DSN` are exempt (`user_data.sh.tftpl:50-61`).

## 7. Conflicts between files

The plan for this document is the code. Where the documents disagree, these are
the differences (code wins):

1. **6.2-infrastructure.md** describes ECS Fargate, an NLB for GPS, Atlas
   PrivateLink, Secrets Manager, S3 + CloudFront and 2 AZs (lines 10-69), and says
   "the current Compose/Terraform files deploy a single EC2 host per deployed
   environment" (lines 80-84). The code deploys an ASG of 3 replicas behind the
   shared ALB (`compute.tf:250-268`), MongoDB on its own EC2 (`mongo.tf`), SSM
   Parameter Store (`ssm.tf`) and 3 AZs (`network/main.tf:36-56`). A note now
   links to this document at the top of that file.
2. **aws-deploy-runbook.md section 1** (lines 20-45): single EC2 + EIP, Caddy
   terminating TLS on the host, security groups `app`/`data`, SSH from
   `admin_cidr`, modules `{network,compute,data}` (line 595), and "QA and PROD
   must not share an account" (line 83). The current code has the ALB topology,
   security groups `alb`/`ec2`/`data`/`mongo`, no SSH rule (SSM only), modules
   `{network,alb,environment}`, and one shared VPC + ALB for both environments
   (`envs/shared/main.tf`). Sections 8-10 of the runbook still apply to the
   manual single-host path.
3. **terraform.md lines 14-18 and 33**: "host fleetpulse.systems -> tg PROD" and
   "www -> 301 to fleetpulse.systems". The code makes the PROD main host
   `grupo1prod.programacionwebuce.net` (`prod/main.tf:64`); `fleetpulse.systems`
   and `www` get a **302** to that host (`compute.tf:162-184`), except
   `/api/*`, `/auth/*`, `/ws*`, `/actuator/health`, which are served on
   `fleetpulse.systems` (`compute.tf:118-137`). Also terraform.md line 63 says
   sg-alb allows 80/443 from `0.0.0.0/0`; the default is Cloudflare ranges only
   (`network/variables.tf:28-32`).
4. **compose.aws.yaml lines 11-12** say the replicas share "RDS, MongoDB Atlas
   and ElastiCache". The default `mongo_mode` is `ec2` (`qa/variables.tf:93-97`,
   `prod/variables.tf:91-95`): MongoDB runs on its own EC2 instance; Atlas is
   only used if `terraform.tfvars` sets `mongo_mode = "atlas"`.
5. **terraform.md lines 174-175** say the MongoDB data volume is "encrypted".
   The code encrypts it only in PROD (`prod/main.tf:87`); the default is `false`
   (`environment/variables.tf:197-201`).
6. **terraform.md lines 15-16** say "1-3 EC2". The ASG is fixed:
   min = max = desired = `replicas` (default 3, `compute.tf:255-257`).
7. **DNS provider**: `shared/main.tf:4-6` says the DNS for `fleetpulse.systems`
   lives at Name.com (ACM CNAME validation), while
   `environment/outputs.tf:13-15` and `terraform.md:160-170` say the records are
   at Cloudflare. Both zones appear to exist; which record lives where is not
   written anywhere (see Not verified).
8. **6.2-infrastructure.md lines 121-125** (Site24x7) monitor PROD at
   `https://fleetpulse.systems`; per the code that host 302s to
   `grupo1prod.programacionwebuce.net` for pages (only the API paths are served
   there).

## 8. Not verified

- **Nobody checked AWS.** Everything above is read from the files in this
  repository. Whether Terraform was applied, how many replicas run, which hosts
  answer today, and the health of the ALB are unknown from files.
- **SSM placeholders.** `SENTRY_DSN`, the Docker Hub token, `SMTP_*` and
  `ALERT_EMAIL_*` are created as `REPLACE_ME` and filled by hand
  (`ssm.tf:93`, `ssm.tf:149-177`); none of these
  stops the stack; an empty Atlas URI does (`user_data.sh.tftpl:50-61`). The real
  values are unknown, so whether alert emails work cannot be known from here.
- **DNS records are manual** (`terraform.md:160-170`): the actual Cloudflare /
  Name.com records, the GPS hostname and its proxy mode are not in the repo.
- **`terraform.tfvars` is git-ignored**: the real `replicas`, `mongo_mode`,
  `atlas_mongodb_uri` and instance types used in each environment are unknown.
- **The ACM certificate** was requested by hand and is only looked up
  (`shared/main.tf:3-6`, `shared/main.tf:39-43`); its validation history is not
  in the repo.
- **customer-page** is not started on the replicas (profile `customer` not
  enabled), but Caddy routes `/track/*` to it (`Caddyfile:63-67`). Whether
  someone enabled the profile by hand on a live replica cannot be proved here.
- **Learner Lab**: credentials and the lab session expire
  (`terraform.md:125-127`); RDS, ElastiCache and the ALB keep billing while the
  lab is off (`terraform.md:244-248`). Whether the lab is currently running is
  unknown.
- **Terraform state** (real resource IDs, security group IDs, EIP associations)
  lives in the state bucket, not in the repo.