# FTW-10 spike: read-only FleetPulse MCP server

A minimal Python MCP server using the official SDK over **stdio**. It exposes one
read-only tool:

- `get_vehicle_status(vehicle_id)` reads `mock_vehicle_states.json`, shaped like
  the Redis hash `vehicle:{id}:state` (lat, lng, speed, heading, ignition,
  battery, engine_state, doors_state, last_seen) and returns those fields plus
  `vehicle_id`, `age_seconds` and `online` (`last_seen` less than 30 seconds ago).

The demo values `now-5s` and `now-120s` in the mock file are resolved to real UTC
timestamps at call time so the online/offline boundary is reproducible.

No Docker is needed for this exercise.

## Run the client

From this directory:

```bash
uv sync
uv run python client.py
```

## Run with MCP Inspector

From this directory:

```bash
uv sync
npx @modelcontextprotocol/inspector uv run --project . python server.py
```

Open the URL printed by Inspector, connect with the **STDIO** transport, list
tools, then call `get_vehicle_status` with `{"vehicle_id": "veh_123"}`.
