# FTW-40: Deploy QA and production environments on AWS

| Field | Value |
| --- | --- |
| Jira | [FTW-40](https://brunosapedro123.atlassian.net/browse/FTW-40) |
| Owner | DevOps/SRE |
| Sprint | Sprint 2 – Platform Foundation |
| Spec status | Draft |
| Course requirement | #6 Cloud (AWS) and PaaS (Confluence 1.3 Scope and technology checklist) |
| Product requirement | None (platform deployment task; supports login and vehicle operations in Confluence 2.1) |
| Branch | `feature/FTW-40-aws-deploy` |

## 1. Context

The Terraform definitions for QA and production (`infra/terraform/envs/qa` and `infra/terraform/envs/prod` from FTW-48), the production Keycloak realm (`infra/keycloak/realm-fleetpulse.json` from FTW-41), and the environment-specific Docker Compose stacks (`infra/compose.qa.yaml` and `infra/compose.prod.yaml`) already exist in the repository, but neither environment has been provisioned or deployed to AWS yet.

This task provisions the QA and production EC2 hosts on AWS, configures Docker, Docker Compose, SSH access, and environment files on each host, starts the Compose stacks, and validates end-to-end traffic through the ALB (FTW-52) while keeping all databases isolated on the private Docker network. It depends on FTW-48 (Terraform), FTW-47 (Docker images), FTW-41 (Keycloak realm), and FTW-52 (ALB); see Confluence 6.2 (`docs/devops/6.2-infrastructure.md`) and `docs/devops/aws-deploy-runbook.md`.

## 2. Requirement

- **Course requirement:** #6 Cloud (AWS) and PaaS (Confluence 1.3): run live QA and production environments on AWS.
- **Product requirement:** none directly; enables live verification of authentication and vehicle management flows in QA and production.
- **In scope:**
  - Provision QA and production AWS infrastructure using `infra/terraform/envs/qa` and `infra/terraform/envs/prod` (FTW-48).
  - Configure both EC2 hosts: install/verify Docker and Docker Compose, configure SSH access for the 3 team members with public keys kept outside the repository, and create the real `.env` file from `.env.example` (setting `FLEETPULSE_DOMAIN`, `PUBLIC_HOSTNAME`, and environment secrets).
  - Start the application stacks using `infra/compose.qa.yaml` and `infra/compose.prod.yaml` (`postgres`, `mongodb`, `redis`, `keycloak`, `core-api`, `api-gateway`, `fleet-app`, `caddy`).
  - Validate that only the ALB (FTW-52) can reach port `80` on each EC2 host and that all databases (`postgres`, `mongodb`, `redis`) remain isolated on the private Docker network (`internal`) with no public host port bindings.
  - Document the deployed environments in `docs/devops/6.2-infrastructure.md` and the deployment procedure in `docs/devops/aws-deploy-runbook.md`.
- **Out of scope:**
  - Building and publishing container images (FTW-47).
  - Provisioning and configuring the Application Load Balancer (FTW-52).
  - Writing the Terraform modules and environment definitions themselves (FTW-48).
  - Migrating from single-EC2 Docker Compose to ECS Fargate / RDS / ElastiCache / MongoDB Atlas (future 6.2 evolution).

## 3. Contract

Infrastructure and deployment contract:

| Area | Contract |
| --- | --- |
| Terraform environments | `infra/terraform/envs/qa` and `infra/terraform/envs/prod` (state files, `backend.hcl`, and `terraform.tfvars` remain outside the repository) |
| EC2 host setup | Amazon Linux 2023 with Docker and Docker Compose plugin; SSH authorized keys for the 3 team members managed outside Git |
| Environment file | Host `.env` copied from `.env.example` with mode `600`, defining real secrets plus `FLEETPULSE_DOMAIN` and `PUBLIC_HOSTNAME` (`qa.<domain>` for QA, `<domain>` for PROD) |
| Compose stacks | `infra/compose.qa.yaml` (`fleetpulse-qa`) and `infra/compose.prod.yaml` (`fleetpulse-prod`) running `postgres`, `mongodb`, `redis`, `keycloak`, `core-api`, `api-gateway`, `fleet-app`, and `caddy` |
| Network & ingress | Security group allows HTTP port `80` on EC2 only from the ALB security group (FTW-52); `caddy` is the single HTTP reverse proxy; `postgres` (`5432`), `mongodb` (`27017`), and `redis` (`6379`) use `expose` on the `internal` Docker network only |
| Release versioning | Root `VERSION` file (Semantic Versioning `MAJOR.MINOR.PATCH`, first release `0.1.0`); Gradle uses `<version>-SNAPSHOT`; `deploy.yml` validates it and, on `main`, also tags images `:<version>` and refuses to overwrite an existing one; git tag `v<version>` after each PROD deploy (runbook section 8.1) |
| Documentation | `specs/FTW-40.md`, `docs/devops/6.2-infrastructure.md` (`Deployed environments (FTW-40)` section), and `docs/devops/aws-deploy-runbook.md` |

## 4. Acceptance criteria

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | QA and PROD stacks are running behind the ALB (FTW-52) | A client requests the health check endpoint via the ALB in QA (`https://qa.<domain>`) and PROD (`https://<domain>`) | Both environments return a healthy HTTP 200 response |
| 2 | The web application (`fleet-app`) and Keycloak are running in QA and PROD | A user logs in through Keycloak and opens the vehicle list in `fleet-app` | Authentication succeeds and the vehicle list loads without errors |
| 3 | The EC2 security groups and Docker Compose stacks are active | Network access is checked from outside the host and from the ALB | Only the ALB can reach EC2 port `80`, and `postgres`, `mongodb`, and `redis` are unreachable from outside and remain on the private `internal` Docker network |
| 4 | `VERSION` holds a valid SemVer value that has not been released yet | A change is pushed to `main` | Every backend image is published as `:<sha>`, `:prod` and `:<version>`; if `:<version>` already exists the deploy fails asking to bump `VERSION` |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Infrastructure | Terraform plan and apply succeed for `envs/qa` and `envs/prod` | `terraform plan` / `terraform apply` | Operator workstation against AWS |
| Smoke / Health | Health endpoint responds HTTP 200 through the ALB | `curl` / browser | QA (`https://qa.<domain>`) and PROD (`https://<domain>`) |
| Network isolation | Port 80 restricted to ALB SG; DB ports (`5432`, `27017`, `6379`) not published on host | `docker compose ps`, `ss -tulpn`, AWS SG check, external port probe | QA and PROD EC2 hosts |
| Manual | Keycloak login and vehicle list in `fleet-app` | Browser (Confluence 8.1 checklist) | QA and PROD web app |

## 6. Observability (ODD)

Container logs are written via Docker `json-file` logging configured in `infra/compose.qa.yaml` and `infra/compose.prod.yaml` (with `max-size` and `max-file` rotation), and EC2 instances have IAM permissions for CloudWatch Logs (FTW-48). Health checks are configured per container (`pg_isready`, `mongosh`, `redis-cli`, Keycloak `--health-enabled=true`, and HTTP health endpoints). Sentry integration and CloudWatch alarms are tracked separately (FTW-63 / FTW-98).

## 7. QA and production impact

- **Validation in QA:** Provision `infra/terraform/envs/qa`, configure SSH keys and `.env` (`FLEETPULSE_DOMAIN=<domain>`, `PUBLIC_HOSTNAME=qa.<domain>`), start `infra/compose.qa.yaml`, verify ALB health check returns 200, confirm DBs are only on the `internal` network, and test login + vehicle list in `fleet-app`.
- **Promotion to production:** After QA validation passes, provision `infra/terraform/envs/prod`, configure `.env` (`FLEETPULSE_DOMAIN=<domain>`, `PUBLIC_HOSTNAME=<domain>`), start `infra/compose.prod.yaml`, and repeat the health, network isolation, and login + vehicle list checks (Confluence 6.1).
- **Configuration per environment:** Separate Terraform state and `terraform.tfvars` (`10.10.0.0/16` / `t3.medium` for QA; `10.20.0.0/16` / `m6i.large` for PROD), separate `.env` files on each EC2 host (never committed to Git), and distinct `FLEETPULSE_DOMAIN` / `PUBLIC_HOSTNAME` values.
- **Rollback:** Roll back a failed Compose deployment by pulling the previous image tag and running `docker compose --env-file .env -f infra/compose.<env>.yaml up -d`; roll back infrastructure changes with `terraform apply` from the previous commit or `terraform destroy` on the affected environment.

## 8. Risks and open points

- **External dependencies:** Deployment cannot be verified end-to-end until container images (FTW-47) and the ALB (FTW-52) are available.
- **Domain placeholder:** `<domain>` in `docs/devops/6.2-infrastructure.md` remains a placeholder until the final domain is assigned (FTW-49) and the deploy completes.
- **SSH key management:** The 3 team members' SSH public keys must be distributed and rotated outside the repository so no private material is ever committed.
- **Single-EC2 availability:** Both environments currently run on a single EC2 host per environment (Confluence 6.2 note); Multi-AZ / managed data services remain a future evolution.

## 9. Links

- Jira: [FTW-40](https://brunosapedro123.atlassian.net/browse/FTW-40); depends on FTW-48, FTW-47, FTW-41, FTW-52
- Confluence: 6.2 AWS cloud infrastructure and environments ([6.2-infrastructure.md](../docs/devops/6.2-infrastructure.md))
- Runbook: [aws-deploy-runbook.md](../docs/devops/aws-deploy-runbook.md)
- Pull request: pending
