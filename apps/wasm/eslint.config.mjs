import { config } from "@fleetpulse/eslint-config/react-internal";

/** @type {import("eslint").Linter.Config[]} */
export default [{ ignores: ["pkg/**", "dist/**", "target/**"] }, ...config];
