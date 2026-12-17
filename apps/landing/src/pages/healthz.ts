// Liveness check for Docker / Caddy. It does not call the CMS on purpose:
// the landing stays "up" (with a notice) even when the CMS is down.
import type { APIRoute } from "astro";

export const GET: APIRoute = () =>
  new Response(JSON.stringify({ status: "UP" }), {
    headers: { "Content-Type": "application/json", "Cache-Control": "no-store" },
  });
