import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import "@fleetpulse/ui/styles.css";
import "./customer.css";
import { App } from "./App";
import { pageLanguage, pageTexts } from "./texts";

type RuntimeConfig = {
  sentryDsn?: string;
  sentryEnvironment?: string;
};

async function start() {
  document.documentElement.lang = pageLanguage();
  // The customer has no theme button: the page follows the phone or the computer.
  if (matchMedia("(prefers-color-scheme: dark)").matches) document.documentElement.dataset.theme = "dark";
  const response = await fetch("/config.json");
  if (!response.ok) throw new Error(`Could not load runtime config: ${response.status}`);
  const config: RuntimeConfig = await response.json();
  // Sentry is a fifth of the code of the page: the map does not wait for it (FTW-103).
  if (config.sentryDsn) void import("./observability/sentry").then(({ initSentry }) => initSentry(config));

  const root = createRoot(document.getElementById("root")!, {
    onUncaughtError: (error) => {
      // Sentry listens to the errors of the window.
      reportError(error);
      root.render(<p role="alert">{pageTexts().failed}</p>);
    },
  });
  root.render(
    <StrictMode>
      <App />
    </StrictMode>
  );
}

void start().catch(() => {
  createRoot(document.getElementById("root")!).render(
    <p role="alert">{pageTexts().failed}</p>
  );
});
