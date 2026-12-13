# ADR-016: Architectures

- **Status:** Accepted
- **Date:** 2026-11-27

## Context
With multiple backend services and two React apps built by a 3-person team, mixing framework/database code with business logic makes testing and future changes hard.

## Options
1. **Layered/anemic MVC** where controllers and JPA/DB models leak into domain logic.
2. **Hexagonal architecture** in the backend and **MVVM** in the React apps.

## Decision
Use Hexagonal architecture (ports and adapters) in the backend services and MVVM in the React apps. These are the two counted architectures for course item 15.

| Architecture | Where in the code | Example |
| --- | --- | --- |
| Hexagonal (backend) | `apps/backend/services/core-api` under `com.fleetpulse.coreapi`: `domain` (entities and rules, plain Java), `application` (use cases in `usecase`, ports in `port`), and `adapters` (`in/web`, `out/persistence`, `out/redis`, `security`, `config`). The domain and the use cases do not import Spring, JPA, Jackson or AWS classes; `adapters.config` wires the use cases with `@Bean` (4.4) | Vehicle list (FTW-43, FTW-129): `adapters.in.web.VehiclesController` (implements the `VehiclesApi` generated from the contract) calls `application.usecase.ListVisibleVehiclesUseCase`, which uses the ports `VehicleCatalogPort` and `LiveStatePort`; `adapters.out.persistence.JdbcVehicleCatalogAdapter` and `adapters.out.redis.RedisLiveStateAdapter` implement them. New modules (for example engine commands) follow the same layout |
| MVVM (React apps) | Each folder of `apps/web/src/features/`: the view component only draws, the view model hook holds the logic and talks to `services/` (4.9) | `features/vehicles/VehicleListView.tsx` (view), `useVehicleList.ts` (view model), `services/vehicleService.ts` (service), `model/vehicle.ts` with types generated from `packages/api-contract/openapi.yaml` (model) |

## Consequences
- **Good:** Domain logic stays decoupled from Spring/DB/UI details, making unit tests (without containers) and adapter swaps much easier. ArchUnit rules (`FTW-57`, `core-api` test `architecture/HexagonalArchitectureTest`) fail the build, in CI too, if `domain` or `application` imports an adapter or a framework class (Spring, JPA, Jackson, AWS).
- **Bad:** More boilerplate (ports, adapters, mappers, ViewModels) for small CRUD endpoints or simple React views.
