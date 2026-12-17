import { defineConfig } from "vitest/config";

// The landing tests only assert on generated HTML, so the node environment is enough.
// lcov is imported by SonarCloud (FTW-131); text keeps the terminal readable.
export default defineConfig({
  test: {
    environment: "node",
    coverage: {
      provider: "v8",
      reporter: ["lcov", "text"],
      reportsDirectory: "coverage",
      include: ["src/**/*.{ts,tsx}"],
      exclude: ["src/**/*.test.{ts,tsx}", "src/**/*.spec.{ts,tsx}", "src/**/*.d.ts", "src/lib/types.ts"],
      // types.ts only has TypeScript types (no runtime code).
      thresholds: { lines: 80 },
    },
  },
});
