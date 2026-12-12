import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

// Local dev only: /api goes to the API, so the browser sees one origin and needs no CORS.
// QA/PROD serve the page and /api behind the same host.
export default defineConfig({
  plugins: [react()],
  server: { port: 5174, proxy: { "/api": process.env.API_URL ?? "http://localhost:8000" } },
});
