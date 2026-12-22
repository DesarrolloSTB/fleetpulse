import { ErrorBoundary } from "@sentry/react";
import { initSentry } from "./observability/sentry";
import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import "@fleetpulse/ui/styles.css";
import { App } from "./App";

initSentry();

createRoot(document.getElementById("root")!).render(
  <StrictMode>
    <ErrorBoundary fallback={<p role="alert">The tracking page could not load.</p>}>
      <App />
    </ErrorBoundary>
  </StrictMode>
);
