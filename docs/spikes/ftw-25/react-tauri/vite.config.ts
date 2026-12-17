import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

// Fixed port so Tauri can open http://localhost:5173 in its window.
// Vite must not watch src-tauri: Rust writes and locks files in src-tauri/target while it
// compiles, and on Windows that makes the Vite watcher fail with EBUSY.
export default defineConfig({
  plugins: [react()],
  clearScreen: false,
  server: {
    port: 5173,
    strictPort: true,
    watch: { ignored: ["**/src-tauri/**"] },
  },
  envPrefix: ["VITE_", "TAURI_"],
});
