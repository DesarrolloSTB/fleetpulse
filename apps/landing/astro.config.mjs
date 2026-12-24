import node from "@astrojs/node";
import { defineConfig } from "astro/config";

// FTW-45: server output (SSR). Every visit reads the texts from the CMS (Strapi, FTW-58),
// with a short in-memory cache, so an editor's change is live without a new deploy.
// The Node adapter in "standalone" mode starts its own HTTP server: HOST and PORT
// come from the environment (compose: 0.0.0.0:4321).
export default defineConfig({
  output: "server",
  adapter: node({ mode: "standalone" }),
  server: { host: true, port: 4321 },
  // Astro puts small scripts inside the page, and the CSP of Caddy only allows files (FTW-237).
  vite: { build: { assetsInlineLimit: 0 } },
});
