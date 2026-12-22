# AWS Learner Lab permissions for the managed services (FTW-205)

Checked on 2026-12-21 in `us-east-1` with the `voclabs` role of the current Learner Lab account.
Run it again if the project moves to another account.

- **Simulated:** `aws iam simulate-principal-policy`. It reads the IAM policy only, so it does not
  show service blocks of the Learner Lab.
- **Real call:** the action was run against AWS.

| Service | Action | Simulated | Real call |
| --- | --- | --- | --- |
| API Gateway | `apigateway:POST`, `GET`, `PUT`, `PATCH`, `DELETE` | Allowed | Empty HTTP API created and deleted |
| API Gateway | VPC Link | Allowed (`apigateway:POST`) | Listed only |
| NLB | `elasticloadbalancing:CreateLoadBalancer`, `CreateListener`, `CreateTargetGroup` | Allowed | Load balancers listed only |
| Elastic IP | `ec2:AllocateAddress`, `AssociateAddress` | Allowed | Addresses listed only |
| Security groups | `ec2:CreateSecurityGroup`, `AuthorizeSecurityGroupIngress`, `CreateNetworkInterface` | Allowed | Not run |
| EventBridge | `events:PutRule`, `PutTargets`, `CreateConnection`, `CreateApiDestination` | Allowed | Connections and API destinations listed only |
| EventBridge Scheduler | `scheduler:CreateSchedule` | Allowed | Not run |
| Secrets Manager | `secretsmanager:CreateSecret` | Allowed | Not run |
| ACM | `acm:RequestCertificate`, `DescribeCertificate` | Allowed | Certificate described only |
| IAM | `iam:PassRole` on `LabRole` | Allowed | Not run |
| IAM | `iam:CreateServiceLinkedRole` on any resource | **Denied** | Not run |
| IAM | `iam:CreateServiceLinkedRole` for EventBridge API destinations | Allowed | Not run |

`LabRole` trusts `apigateway.amazonaws.com`, `events.amazonaws.com` and `scheduler.amazonaws.com`.
The service-linked roles of API Gateway (used by VPC Link) and Elastic Load Balancing already exist.
The one of EventBridge API destinations does not exist yet: the first connection creates it.

## What the next tasks must know

- **FTW-207, domain:** QA moved to `grupo1qa.programacionwebuce.net` on 2026-12-21. The course
  manages that zone, and our ACM certificate only covers `fleetpulse.systems` and
  `*.fleetpulse.systems`, so an API Gateway custom domain needs a new certificate and a DNS record
  from the course. The default `execute-api` URL of the API needs neither.
- **FTW-213, Elastic IPs:** 4 of the 5 addresses of the account are in use. An NLB uses one address
  per subnet, so reuse the address `fleetpulse-qa-gps` instead of allocating new ones.
- **FTW-206 and FTW-216:** creating a VPC Link and an EventBridge connection was not tested for
  real. Create those first in each task, before the resources that depend on them.

The test left no resource behind: the list of HTTP APIs was empty after the check.
