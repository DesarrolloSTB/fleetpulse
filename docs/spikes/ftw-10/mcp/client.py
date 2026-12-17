"""Tiny MCP stdio client: list tools and call get_vehicle_status three times."""

from __future__ import annotations

import asyncio
from pathlib import Path

from mcp import ClientSession, StdioServerParameters
from mcp.client.stdio import stdio_client

ROOT = Path(__file__).resolve().parent


async def main() -> None:
    server = StdioServerParameters(
        command="uv",
        args=["run", "--project", str(ROOT), "python", str(ROOT / "server.py")],
    )
    async with stdio_client(server) as (read, write):
        async with ClientSession(read, write) as session:
            await session.initialize()
            tools = await session.list_tools()
            print("Tools exposed:", [tool.name for tool in tools.tools])
            for vehicle_id in ("veh_123", "veh_456", "veh_unknown"):
                result = await session.call_tool(
                    "get_vehicle_status", {"vehicle_id": vehicle_id}
                )
                text = result.content[0].text if result.content else ""
                print(f"{vehicle_id} (is_error={result.is_error}): {text}")


if __name__ == "__main__":
    asyncio.run(main())
