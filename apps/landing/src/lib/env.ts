// Server settings. `process.env` holds the real environment (Docker / compose, read at runtime);
// `import.meta.env` adds the values of a local `.env` file during `pnpm dev`. The real
// environment wins.
export function runtimeEnv(): Record<string, string | undefined> {
  const fromFile = (import.meta.env ?? {}) as Record<string, string | undefined>;
  return { ...fromFile, ...process.env };
}
