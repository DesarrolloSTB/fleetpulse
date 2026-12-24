import { defineConfig, mergeConfig } from "vitest/config";
import viteConfig from "./vite.config";

export default mergeConfig(
  viteConfig,
  defineConfig({
    test: {
      environment: "jsdom",
      setupFiles: "./vitest.setup.ts",
      // lcov is imported by SonarCloud (FTW-131); text keeps the terminal readable.
      coverage: {
        provider: "v8",
        reporter: ["lcov", "text"],
        reportsDirectory: "coverage",
        include: ["src/**/*.{ts,tsx}"],
        exclude: ["src/**/*.test.{ts,tsx}", "src/**/*.spec.{ts,tsx}", "src/**/*.d.ts"],
        thresholds: { lines: 80 },
      },
    },
  }),
);
