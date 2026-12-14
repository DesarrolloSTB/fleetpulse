import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { AuthProvider } from "react-oidc-context";
import { ErrorBoundary } from "@sentry/react";
import "@fleetpulse/ui/styles.css";
import "./app.css";
import { App } from "./App";
import { oidcConfig } from "./auth/oidcConfig";
import { loadConfig } from "./config/runtimeConfig";
import { initSentry } from "./observability/sentry";
import { setApiBaseUrl } from "./services/apiClient";

async function start() {
  // The URLs of each environment are read before the first render.
  const config = await loadConfig();
  setApiBaseUrl(config.apiBaseUrl);
  initSentry(config);

  const queryClient = new QueryClient();

  createRoot(document.getElementById("root")!).render(
    <StrictMode>
      {/* Reports render errors to Sentry; a no-op when Sentry is off. */}
      <ErrorBoundary fallback={<p role="alert">Something went wrong. Reload the page to try again.</p>}>
        <AuthProvider {...oidcConfig(config, window.location.origin, import.meta.env.BASE_URL)}>
          <QueryClientProvider client={queryClient}>
            <App />
          </QueryClientProvider>
        </AuthProvider>
      </ErrorBoundary>
    </StrictMode>,
  );
}

void start();
