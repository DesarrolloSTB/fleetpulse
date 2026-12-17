# FTW-60: Publish live positions over WebSocket

| Field | Value |
| --- | --- |
| Jira | [FTW-60](https://brunosapedro123.atlassian.net/browse/FTW-60) |
| Owner | Esteban Narváez (Backend) |
| Sprint | Sprint 3 |
| Spec status | Draft |
| Course requirement | #14 Communication methods (Confluence 1.3 Scope and technology checklist) |
| Product requirement | Live map of US-05 and US-06 (Confluence 2.1): the marker moves without reloading |
| Branch | `feature/FTW-60-websocket` |

## 1. Context

The fleet app and the customer page must show each vehicle moving on the map as soon as a new
position arrives. Asking the REST API every few seconds is slow and wastes requests, so the
server pushes each change over a WebSocket (Confluence 4.7).

5.3 already decides the flow: whoever stores a position updates `vehicle:{id}:state` in Redis
and publishes the message on a Redis pub/sub channel. core-api listens to those channels and
forwards each message to the apps that are subscribed. With several core-api replicas behind
the load balancer, every replica listens to Redis, so a message reaches a user whatever replica
holds their connection.

What exists today:

- `core-api`: REST vehicle list with Keycloak JWT (FTW-43, FTW-56). No WebSocket code.
- `api-gateway`: route `ws` (`/ws/**` to core-api) with its own rate limit. `/ws` was not in the
  public paths, so a browser handshake without an `Authorization` header was rejected there;
  this task adds it.
- The FTW-18 spike (`docs/spikes/ftw-18`) proved STOMP on `/ws` with `/topic/vehicle.1.position`.
- Nobody publishes on the Redis channels yet: FTW-59 has no pull request and FTW-130
  (OsmAnd ingestion) has no owner.

Depends on: Confluence 4.7, 5.3, 7.1, ADR-016 (hexagonal core-api), FTW-17, FTW-43, FTW-59.

## 2. Requirement

- **Course requirement:** #14: WebSocket (STOMP) next to REST and GraphQL, used for what needs
  real time.
- **Product requirement:** the live map moves with every new position.
- **In scope:**
  - STOMP endpoint `/ws` and a simple broker for `/topic`.
  - The five channels of 4.7 and 5.3, forwarded from Redis without renaming and without
    changing the message.
  - Keycloak token checked on the STOMP `CONNECT`.
  - Subscription rules per role (section 3).
  - Integration test: one subscriber gets a position, one foreign subscription is rejected.
- **Out of scope:**
  - Producing the messages: FTW-59 (positions), alerts in Sprint 4, commands and engine
    requests in Sprint 5. The message format is decided by each producer, following 4.7.
  - The customer page with a link token: the link token has no task yet.
  - Alerts of their own vehicles for owners and drivers, and engine requests for owners: they
    come with the alert and engine stop features.
  - The map screen: FTW-61.

## 3. Contract

**Endpoint:** `/ws`, STOMP over WebSocket (WSS in QA and PROD, through the gateway and the ALB).
No SockJS. Heartbeat every 10 seconds both ways, so the ALB never closes an idle connection.

**Connect:** the app sends its Keycloak access token in the `CONNECT` frame:

```text
CONNECT
accept-version:1.2
Authorization:Bearer <access token>
```

A missing, expired or invalid token gets a STOMP `ERROR` frame and the connection is closed.

**Channels** (topic `/topic/{channel}`, same names as the Redis channels of 5.3):

| Channel | Who may subscribe now |
| --- | --- |
| `vehicle.{id}.position` | Users who see the vehicle: admin of its account, its owner, its driver |
| `vehicle.{id}.commands` | Same rule as `vehicle.{id}.position` |
| `account.{id}.positions` | `ACCOUNT_ADMIN` of that account |
| `account.{id}.alerts` | `ACCOUNT_ADMIN` of that account |
| `account.{id}.engine-requests` | `ACCOUNT_ADMIN` of that account |

`{id}` is the UUID of the vehicle or the account. "Sees the vehicle" is the same rule as the
vehicle list (`VehicleCatalogPort.findVisibleTo`), so REST and WebSocket never disagree.
Any other destination, and any `SEND` from a client, is rejected.

**Message:** forwarded exactly as published in Redis. Example from 4.7:

```json
{"type":"position","vehicleId":"...","time":"2026-11-26T19:30:00Z","lat":-0.224167,
 "lng":-78.493333,"speed":47.2,"ignition":true,"battery":82,"online":true}
```

After a reconnection the app reads the current state again from `GET /api/v1/vehicles`,
because Redis pub/sub does not keep missed messages (5.3).

**Architecture (hexagonal, `com.fleetpulse.coreapi`):**

| Layer | Piece | What it does |
| --- | --- | --- |
| Input adapter | `adapters/in/websocket/WebSocketConfig` | `/ws`, `/topic` broker, heartbeat |
| Input adapter | `adapters/in/websocket/RedisChannelForwarder` | Listens to the five Redis patterns and sends each message to `/topic/{channel}` |
| Input adapter | `adapters/in/websocket/StompAuthInterceptor` | Checks the token on `CONNECT`, the rule on `SUBSCRIBE`, rejects `SEND` |
| Application | `AuthorizeChannelSubscriptionUseCase` | Channel rules: vehicle channels through `VehicleCatalogPort`, account channels through `ChannelAccessPort` |
| Output port | `ChannelAccessPort` | "Is this user the admin of this account?" |
| Output adapter | `JdbcChannelAccessAdapter` | SQL on `user_profile` |

**Configuration:** none new. It uses the Keycloak issuer and Redis settings that core-api
already has. `SecurityConfig` lets the `/ws` handshake in without a bearer header; the token is
checked on `CONNECT` instead.

## 4. Acceptance criteria

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | An admin subscribed to `vehicle.{id}.position` of a vehicle of their account | A position is published in Redis on that channel | The admin receives the same JSON in under one second |
| 2 | A driver | Subscribes to a vehicle that is not theirs | The subscription is rejected and no message arrives |
| 3 | A `CONNECT` without a token or with an invalid one | It is sent | The server answers with `ERROR` and closes the connection |
| 4 | An admin of account A | Subscribes to `account.{B}.positions` | The subscription is rejected |
| 5 | Two core-api replicas | A message is published in Redis | Subscribers on both replicas receive it |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Unit | Channel name parsing and the rule per role | JUnit 5 with a fake `ChannelAccessPort` | CI on every PR |
| Integration | Criteria 1 to 4 with a real STOMP client, PostgreSQL and Redis | Testcontainers, Spring `WebSocketStompClient` | CI on every PR |
| Manual | Publish in Redis with `redis-cli PUBLISH` and see the message in the browser | Fleet app or a STOMP test page | Local and QA |

Test case IDs from 8.1 covered by this task: the live map cases of US-05 and US-06, once the
producer (FTW-59) exists.

## 6. Observability (ODD)

- Log at `INFO`: connect and disconnect with the user id (never the token), rejected
  subscriptions with user and channel.
- Log at `WARN`: a Redis message that cannot be forwarded.
- Check: actuator health shows Redis `UP`; `redis-cli PUBSUB NUMPAT` shows 5 patterns per
  replica.

## 7. QA and production impact

- **Validation in QA:** connect from the fleet app through the gateway and the ALB, publish a
  position with `redis-cli PUBLISH vehicle.<id>.position '<json>'` and see it arrive. When
  FTW-59 exists: send a position from the phone and see it on the map in under one second
  (Definition of done).
- **Promotion to production:** in the weekly `test` → `main` PR, after the QA check passes
  (Confluence 6.1).
- **Configuration per environment:** the gateway must let `/ws/**` through without a bearer
  header (core-api checks the token on `CONNECT`). ALB idle timeout stays above the 10 second
  heartbeat.
- **Rollback:** revert the PR; the REST vehicle list keeps working without live updates.

## 8. Risks and open points

- The gateway rejected `/ws`: this task adds `/ws` and `/ws/**` to
  `fleetpulse.gateway.security.public-paths`. The token is still checked by core-api on CONNECT.
- No producer yet: until FTW-59 and FTW-130 are done the Definition of done (phone to app in
  under one second) cannot be shown in QA.
- Customer page subscriptions wait for the link token task.
- The simple broker keeps subscriptions in memory per replica. That is enough because Redis
  does the fan-out between replicas; a full broker (RabbitMQ) is not needed (YAGNI).

## 9. Links

- Jira: FTW-60, FTW-59, FTW-130, FTW-61
- Confluence: 4.7 GPS ingestion protocols and WebSocket channels, 5.3 Redis live-state key
  schema, 7.1
- Pull request: <link when opened>
