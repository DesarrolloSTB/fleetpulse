"""Minimal read-only MCP server for the FTW-10 spike.

It exposes one tool, get_vehicle_status(vehicle_id), backed by a mock JSON file
modelled on the Redis hash `vehicle:{id}:state`. Nothing is written anywhere.
"""

from __future__ import annotations

import json
import re
from datetime import datetime, timedelta, timezone
from pathlib import Path

from mcp.server.mcpserver import MCPServer
from mcp.server.mcpserver.exceptions import ToolError

MOCK_FILE = Path(__file__).resolve().with_name("mock_vehicle_states.json")
ONLINE_WINDOW_SECONDS = 30
mcp = MCPServer("fleetpulse-readonly")


def _resolve_last_seen(value: str) -> str:
    """Demo convenience: 'now-5s' becomes a real UTC timestamp at call time."""
    match = re.fullmatch(r"now-(\d+)s", value)
    if not match:
        return value
    moment = datetime.now(timezone.utc) - timedelta(seconds=int(match.group(1)))
    return moment.isoformat(timespec="seconds").replace("+00:00", "Z")


@mcp.tool()
def get_vehicle_status(vehicle_id: str) -> dict:
    """Return the read-only cached state of one vehicle.

    Reads the mock Redis-style hash `vehicle:{vehicle_id}:state` and adds
    `online` (last_seen less than 30 seconds ago) and `age_seconds`.
    """
    states = json.loads(MOCK_FILE.read_text(encoding="utf-8"))
    key = f"vehicle:{vehicle_id}:state"
    state = states.get(key)
    if state is None:
        raise ToolError(f"Unknown vehicle_id: {vehicle_id}")

    result = dict(state)
    result["vehicle_id"] = vehicle_id
    result["last_seen"] = _resolve_last_seen(str(state["last_seen"]))
    seen_at = datetime.fromisoformat(result["last_seen"].replace("Z", "+00:00"))
    age_seconds = (datetime.now(timezone.utc) - seen_at).total_seconds()
    result["age_seconds"] = round(age_seconds, 1)
    result["online"] = 0 <= age_seconds < ONLINE_WINDOW_SECONDS
    return result


if __name__ == "__main__":
    mcp.run()
