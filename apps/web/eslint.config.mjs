import { config } from "@fleetpulse/eslint-config/vite";

/** @type {import("eslint").Linter.Config[]} */
// src-tauri holds Rust, Kotlin and their build output, never code for ESLint.
export default [...config, { ignores: ["src-tauri/**"] }];
