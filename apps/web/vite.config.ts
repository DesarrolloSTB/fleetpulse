import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

// The Tauri CLI sets TAURI_ENV_PLATFORM when it runs `pnpm dev:tauri` or `pnpm build:qa|prod` (FTW-89).
const isTauri = Boolean(process.env.TAURI_ENV_PLATFORM);

// shortcut: dev-only proxy, add CORS/ALB routing when web and API are served from different origins
export default defineConfig({
  // Web: served under /app/ by the fleet image and Caddy (FTW-47).
  // Tauri: the app is the root of its own origin (http://tauri.localhost/, FTW-89).
  base: isTauri ? "/" : "/app/",
  define: { "import.meta.env.TAURI_ANDROID": process.env.TAURI_ENV_PLATFORM === "android" },
  plugins: [react()],
  // Vite must not watch the Rust build output of src-tauri (FTW-25 spike, EBUSY on Windows).
  server: {
    watch: { ignored: ["**/src-tauri/**"] },
    proxy: {
      "/actuator": "http://localhost:8000",
      "/api": "http://localhost:8000",
      "/assistant": "http://localhost:8000",
    },
  },
  // Keep the Rust errors of `tauri dev` visible in the terminal.
  clearScreen: false,
});
