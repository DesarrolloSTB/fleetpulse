# 11.1 Spike: WebSockets, GraphQL and gRPC

Jira: FTW-18 · Owner: Esteban Narváez (Backend) · Branch: `feature/FTW-18-spike`.
Full notes: Confluence *FleetPulseWeb > 11. Training > 11.1*.

One small Spring Boot app (same versions as the backend: Spring Boot 4.1.3, Java 21) with
one example of each method. It is a standalone build, not part of the root build or CI.

## Run it

```bash
./gradlew -p spikes/ftw-18 bootRun
```

| Method | Where | How to check |
| --- | --- | --- |
| REST | `GET http://localhost:8090/api/v1/vehicles` | `curl http://localhost:8090/api/v1/vehicles` |
| GraphQL | `http://localhost:8090/graphiql` | Run `{ fleetSummary { total online offline } }` |
| WebSocket (STOMP) | endpoint `/ws`, channel `/topic/vehicle.1.position` | Open `http://localhost:8090/`: one position per second |

## What each part shows

| Method | Spring support | Use in FleetPulse (ADR-005) |
| --- | --- | --- |
| REST | `spring-boot-starter-webmvc`, `@RestController`, `@GetMapping` | Actions and CRUD (FTW-16 contract) |
| GraphQL | `spring-boot-starter-graphql`, `schema.graphqls`, `@QueryMapping` | Dashboard reads, one query for many entities |
| WebSocket | `spring-boot-starter-websocket`, `@EnableWebSocketMessageBroker`, `SimpMessagingTemplate` | Live map: the server pushes positions, no polling |
| Webhooks | A plain REST `POST` endpoint that receives events | Payments and n8n (not in this spike) |
| gRPC | Not built | Optional; discarded for GPS ingestion (ADR-028, Proposed) |

## Files

- `VehicleRestController.java`: REST endpoint with one fake vehicle.
- `FleetGraphqlController.java` and `graphql/schema.graphqls`: `fleetSummary` query.
- `WebSocketConfig.java`: STOMP endpoint `/ws` and simple broker on `/topic`.
- `PositionPublisher.java`: `@Scheduled` job that sends a fake position every second.
- `static/index.html`: test page with the STOMP client (`@stomp/stompjs` from a CDN).
