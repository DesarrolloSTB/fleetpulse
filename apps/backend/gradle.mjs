// Cross-platform launcher for the Gradle Wrapper next to this file (apps/backend).
// Turborepo runs package scripts through the OS shell, so Windows needs gradlew.bat
// while Linux/macOS (CI) needs ./gradlew.
import { spawnSync } from "node:child_process";

const wrapper = process.platform === "win32" ? "gradlew.bat" : "./gradlew";
const result = spawnSync(wrapper, process.argv.slice(2), {
  stdio: "inherit",
  shell: true,
});

process.exit(result.status ?? 1);
