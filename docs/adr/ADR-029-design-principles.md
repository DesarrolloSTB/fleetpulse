# ADR-029: Design principles and where they are applied

- **Status:** Proposed
- **Date:** 2026-12-01
- **Jira:** FTW-35, FTW-57
- **Course:** 1.3 items 10 and 15

## Context
Course item 10 asks for at least four design principles, and the professor reported that SOLID is mandatory. The team needs one place that states where each principle shows in the code so it can be reviewed and defended (`FTW-106`).

## Options
1. SOLID plus DRY, KISS, and YAGNI as the four counted principles, with GRASP as extra guidance.
2. Also count GRASP and list additional principles.

## Decision
Option 1 (Proposed, review by Bruno and Daniel): adopt SOLID (mandatory), DRY, KISS, and YAGNI as the four counted principles, with GRASP as extra guidance. Four principles satisfy item 10; GRASP helps decide where a responsibility belongs without complicating the defense.

| Principle | Where it is applied | How it is checked |
| --- | --- | --- |
| SOLID – Single responsibility | `IngestOsmandPositionUseCase` (gps-gateway) only orchestrates one OsmAnd position: build it, find the device, publish it; `Position` only validates a position; `ApiErrorWriter` (`libs/web-security`) only writes the JSON error of a 401 or 403 | `IngestOsmandPositionUseCaseTest`, `PositionTest`, `JsonSecurityErrorsTests` |
| SOLID – Open/closed | Use cases depend on ports, so a new adapter does not change them: FTW-59 replaces `LogPositionPublisher` with a real publisher behind `PublishPositionPort` without touching `IngestOsmandPositionUseCase`; `RedisWindowRateLimiter` (api-gateway) depends on the `RateLimitStore` interface | Use case tests with fakes; code review |
| SOLID – Liskov substitution | Any `ChatModelPort` works in `AskAssistantUseCase`: `SpringAiChatModelAdapter` in production, `FakeChatModel` in the test; any `RateLimitStore` works in the gateway: `RedisRateLimitStore` in production, `InMemoryRateLimitStore` in `ApiGatewayApplicationTests` | `AskAssistantUseCaseTest`, `ApiGatewayApplicationTests` |
| SOLID – Interface segregation | Small ports per need instead of one big repository: `VehicleCatalogPort`, `LiveStatePort`, `VehicleRegistryPort`, `AccountPort`, `UserDirectoryPort`, `IdentityProviderPort`, `ShareLinkPort`, `ChannelAccessPort` (core-api) | ArchUnit (`FTW-57`, `HexagonalArchitectureTest`): every class in `application.port` is an interface |
| SOLID – Dependency inversion | `domain` and `application` never import Spring, JPA, Jackson, AWS or `adapters`; Spring wires the adapters to the use cases in `adapters.config` (`VehicleConfiguration`, `TrackingConfiguration`) | ArchUnit (`HexagonalArchitectureTest`, rules in `HexagonalRules`; `HexagonalRulesCatchViolationsTest` proves the rules fail on a violation) |
| DRY | One contract, `packages/api-contract/openapi.yaml`: the Java interfaces the controllers implement (`VehiclesApi`, `AccountApi`, `PublicApi`, FTW-158) and the TypeScript types of the web app (`apps/web/src/model/vehicle.ts`) are generated from it; one error body (`code`, `message`, optional `details`) written by `ErrorResponse` and `ApiErrorWriter`; one security library (`libs/web-security`) shared by core-api and assistant | The generated code is rebuilt on every build; contract tests in `VehicleApiEndToEndTests` |
| KISS | Redis publish and subscribe (`RedisChannelForwarder`) instead of a message broker; REST, with GraphQL only for dashboard reads (`ADR-005`); no gRPC (`ADR-028`) | Each new technology needs an ADR |
| YAGNI | Only what a story asks for: OsmAnd is the only GPS protocol, positions are only logged until FTW-59, Mongo has only its health check until route history (Sprint 4); each limit is a `shortcut:` comment that names when it is lifted (`docs/cut-over.md`) | Every PR links a Jira task with a story (`FTW-34`) |
| GRASP (guidance) | Information expert: `Plan.allowsAnotherVehicle()` decides the vehicle limit because the plan knows it, and `ShareLink.unavailableAt()` decides whether a link is revoked, expired or ended; Controller: `VehiclesController` stays thin and calls one use case per operation | `PlanTest`, `ShareLinkTest`, `VehiclesControllerTest` |

## Consequences
- **Good:** The architecture defense (`FTW-106`) can point to concrete classes, ArchUnit rules (`FTW-57`), the PR template (`FTW-34`), and tests.
- **Bad:** Still Proposed (review by Bruno and Daniel). The table names code that exists on `refactor` (FTW-165); a PR that renames or removes one of these classes must update it.
