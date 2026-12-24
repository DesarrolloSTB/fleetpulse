import { ErrorBoundary } from "@sentry/react";
import { initSentry } from "./observability/sentry";
import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import "@fleetpulse/ui/styles.css";
import "./customer.css";
import { App } from "./App";

type RuntimeConfig = {
  sentryDsn?: string;
  sentryEnvironment?: string;
};

async function start() {
  // The customer has no theme button: the page follows the phone or the computer.
  if (matchMedia("(prefers-color-scheme: dark)").matches) document.documentElement.dataset.theme = "dark";
  const response = await fetch("/config.json");
  if (!response.ok) throw new Error(`Could not load runtime config: ${response.status}`);
  const config: RuntimeConfig = await response.json();
  initSentry(config);

  createRoot(document.getElementById("root")!).render(
    <StrictMode>
      <ErrorBoundary fallback={<p role="alert">The tracking page could not load.</p>}>
        <App />
      </ErrorBoundary>
    </StrictMode>
  );
}

void start().catch(() => {
  createRoot(document.getElementById("root")!).render(
    <p role="alert">The tracking page could not load.</p>
  );
});
