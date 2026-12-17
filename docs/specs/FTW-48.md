# FTW-48: Terraform per environment (QA and production) and connection to the CMS PaaS

Retroactive spec (SDD template, `specs/_template.md`), required by FTW-36. The task was merged
before its spec existed, so this file is written from the merged code and records what is
still open. A point without evidence in the repository is marked **To confirm**.

| Field | Value |
| --- | --- |
| Jira | [FTW-48](https://brunosapedro123.atlassian.net/browse/FTW-48) |
| Owner | Bruno Sampedro (DevOps/SRE) |
| Sprint | Sprint 2 – Platform Foundation |
| Spec status | Implemented (retroactive), never applied to AWS |
| Course requirement | #6 Cloud (AWS) and PaaS (Jira label `req-06`; Confluence 1.3) |
| Product requirement | None (platform task) |
| Branch | `feature/FTW-48-terraform` (merged into `dev` with PR #12) |

## 1. Context

FTW-28 approved the AWS design in Confluence 6.2: one EC2 host per environment running Docker
Compose, with managed data services as a later evolution. The Jira text of FTW-48 asks for a
different stack (ECS Fargate, RDS, ElastiCache, MongoDB Atlas, Terraform workspaces). The
implementation follows 6.2 and records the difference in `docs/devops/terraform.md` section 1.
FTW-40 depends on this task.

## 2. Requirement

- **Course requirement:** #6 (see Confluence 1.3): infrastructure on AWS, plus a PaaS.
- **Product requirement:** none.
- **In scope:** network, EC2 host with IAM role, S3 backups, DynamoDB `command_audit`, remote
  state layout, one directory per environment, cost estimate.
- **Out of scope (by decision):** ECS, RDS, ElastiCache, Atlas, ALB, NLB, NAT, Route 53 (6.2
  evolution). **Not done:** the CMS PaaS (marked TODO in the docs).

## 3. Contract

| Area | Contract |
| --- | --- |
| Modules | `infra/terraform/modules/network` (VPC, 2 public and 2 private subnets, security groups, DynamoDB endpoint, optional NAT), `modules/compute` (EC2 Amazon Linux 2023, IMDSv2, EBS — unencrypted in Learner Lab because the `voclabs` role cannot use the `aws/ebs` KMS key and encrypted launches fail with `Client.InternalError`, Elastic IP, user-data with Docker and Compose, IAM role), `modules/data` (S3 backups with lifecycle, DynamoDB `command_audit`) |
| Environments | `infra/terraform/envs/qa` (`10.10.0.0/16`, `t3.medium`, 60 GB) and `envs/prod` (`10.20.0.0/16`, `m6i.large`, 100 GB), each with its own state |
| Remote state | S3 bucket and DynamoDB lock table, template in `infra/terraform/backend.hcl.example` (bootstrap by hand) |
| Variables | `terraform.tfvars.example` per environment; `admin_cidr` required; real `terraform.tfvars` and `backend.hcl` ignored by Git |
| Secrets | None in the repository; the instance role reads only `fleetpulse-*` secrets and `/fleetpulse/*` parameters |

## 4. Acceptance criteria

The criteria of the Jira task, written as Given / When / Then. Checked on 2026-12-01 against
`dev` at `f1f4bf2`.

| # | Given | When | Then | Status |
| --- | --- | --- | --- | --- |
| 1 | An empty AWS account | `terraform apply` runs in `envs/qa` and `envs/prod` | Each environment is created from scratch without manual steps | **Not verified:** `terraform plan` and `apply` were never run (`docs/devops/terraform.md` says so). The remote state bucket, lock table, `backend.hcl` and `terraform.tfvars` are manual steps. The stack also differs from the Jira text (EC2 and Compose instead of ECS, RDS, ElastiCache and Atlas) |
| 2 | The repository | A reviewer looks for secrets | There is none | Met: only `*.example` files; `.gitignore` covers `terraform.tfvars`, `backend.hcl` and state files |
| 3 | The task | A reviewer looks for the monthly cost | It is documented | Met: `docs/devops/terraform.md` section 5 (QA about 35–45 USD, production about 85–100 USD for the resources this code creates) |
| 4 | The headless CMS | The environment is created | A CMS space exists per environment (Jira description) | **Not done:** marked TODO in `docs/devops/terraform.md` section 1 |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Static | Formatting | `terraform fmt -check -recursive infra/terraform` | Run by the author |
| Static | Providers and schema | `terraform init -backend=false` and `terraform validate` in each environment | Run by the author |
| Plan | What would change in AWS | `terraform plan` | **Pending:** needs AWS credentials and a review |
| Manual | The host boots with Docker and Compose and serves the QA stack | SSH or SSM Session Manager | QA environment, once applied |

None of these checks runs in CI yet. **To confirm** whether `fmt` and `validate` should be added
to `ci.yml`.

## 6. Observability (ODD)

The instance role allows CloudWatch Logs. No alarm or dashboard is defined by this task:
**To confirm** in FTW-98 or FTW-63.

## 7. QA and production impact

- **Validation in QA:** bootstrap the state, run `terraform plan` (reviewed), then
  `terraform apply` in `envs/qa`; check that the host has Docker and Compose and that the
  security groups match 6.2.
- **Promotion to production:** the same in `envs/prod`, after QA works, through the weekly
  `test` → `main` PR approved by Thursday 18:00 (Confluence 6.1).
- **Configuration per environment:** separate directories, CIDRs, instance sizes, backup
  lifecycle and state keys; `admin_cidr` set in each `terraform.tfvars`.
- **Rollback:** `terraform destroy` of the environment, or revert the merge commit of PR #12
  before anything is applied.

## 8. Risks and open points

- **Jira text and implementation differ:** ECS, RDS, ElastiCache, Atlas and workspaces in Jira;
  EC2, Compose and directories in the code (approved by 6.2). Proposal: update the Jira text or
  record the choice in 9. Decisions.
- **CMS PaaS missing:** the hosted CMS or a container on the host is still to decide.
- **Never applied:** the first `apply` may fail on account-specific settings (for example the
  DynamoDB table name if QA and production share an account).

## 9. Links

- Jira: [FTW-48](https://brunosapedro123.atlassian.net/browse/FTW-48); depends on FTW-28;
  blocks FTW-40
- Confluence: 6.2 AWS cloud infrastructure and environments; 9. Decisions
- Commits: `7905624` modules; `5160d67` environments and remote state; `cf2ae62` docs
- Pull request: #12 (`feature/FTW-48-terraform` → `dev`)
