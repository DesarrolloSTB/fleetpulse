# FTW-92: Route maths WebAssembly module

| Field | Value |
| --- | --- |
| Jira | [FTW-92](https://brunosapedro123.atlassian.net/browse/FTW-92) |
| Spec status | Accepted |
| Product requirement | Client-side route calculations |

## 1. Context

The web app needs local route simplification and distance calculations without a backend request. The module is in `apps/wasm` and is exposed by the `@fleetpulse/wasm` workspace package.

## 2. Requirement

Use an iterative Douglas-Peucker algorithm to simplify latitude/longitude pairs and calculate the nearest distance from a point to a route in metres. Load WebAssembly once and use the matching JavaScript implementation when WebAssembly cannot load.

## 3. Contract

| Request or condition | Result |
| --- | --- |
| `simplify_route(points, tolerance_m)` | Return the simplified latitude/longitude pairs. |
| `distance_to_route(lat, lon, route)` | Return distance to the nearest route segment in metres. |
| Empty route | Simplification returns an empty list; distance is positive infinity. |
| Odd number of coordinates | Ignore the final unmatched coordinate. |
| One-point route | Keep its point when simplifying; return distance to that point. |

## 4. Acceptance criteria

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | Valid coordinate pairs | Simplifying a route | Douglas-Peucker keeps endpoints and points outside the tolerance. |
| 2 | Empty, odd-length or one-point input | Calling either operation | The result is safe and deterministic. |
| 3 | WebAssembly is missing or fails to load | Calling the TypeScript wrapper | The JavaScript implementation returns the same result. |
| 4 | The WebAssembly artifact is built | Running package tests | A test compares JavaScript and WebAssembly results. |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Rust | Simplification, distance and edge cases | Cargo tests | `apps/wasm` |
| TypeScript | JavaScript maths, loading fallback and WebAssembly parity | Vitest | `apps/wasm` |

## 6. Observability (ODD)

The module reports no telemetry. A failed WebAssembly load uses JavaScript instead.

## 7. QA and production impact

The package's regular build compiles TypeScript only; the Rust build is a separate command run explicitly in CI. Other workspace packages therefore do not need Rust installed. CI builds the crate with Rust 1.85.0 and wasm-bindgen 0.2.100 before the frontend tests. Simplifying 10,000 points took 2.2 ms in Node 22 (median of 30 runs); plain JavaScript took 2.0 ms. It was not measured in a browser yet.

## 8. Risks

The route history screen (FTW-75) and trips (FTW-199) do not exist yet, so neither screen is connected to this module. The JavaScript implementation remains necessary where the generated WebAssembly module cannot load.
