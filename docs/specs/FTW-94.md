# FTW-94: Enforce contract roles in core-api

| Field | Value |
| --- | --- |
| Jira | [FTW-94](https://brunosapedro123.atlassian.net/browse/FTW-94) |
| Owner | Esteban Narváez (Backend) |
| Sprint | Sprint 5B |
| Spec status | Draft |
| Product requirement | Endpoint role authorization |
| Branch | `feature/FTW-94-roles` |

## 1. Context

The contract defines allowed roles in each operation's `x-roles`.

## 2. Requirement

Check roles on every implemented controller method. Preserve account and vehicle access checks.

## 3. Contract

| Request | API result |
| --- | --- |
| Public operation | No bearer token required. |
| Protected operation without a token | 401. |
| Protected operation without an allowed role | 403 when method authorization runs. |
| Allowed role | Continue to the operation's account and resource checks. |

## 4. Acceptance criteria

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | An implemented operation | The role matrix runs | The handler has a contract rule and its authorization decision matches. |
| 2 | A user in another account | The caller supplies a foreign vehicle or user ID | Return 403 or 404 and preserve the records. |

## 5. Test plan

Discover implemented methods through Spring MVC. Check the filter chain and method authorization for each role, a roleless token and an anonymous request. Exercise cross-account requests through MVC with the existing fixtures.
