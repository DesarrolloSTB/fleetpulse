import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { QueryClientProvider } from "@tanstack/react-query";
import { AuthProvider } from "react-oidc-context";
import { isTauri } from "@tauri-apps/api/core";
import { ErrorBoundary } from "@sentry/react";
import "@fleetpulse/ui/styles.css";
import "./app.css";
import "./shell/shell.css";
import "./shell/topBar.css";
import "./shell/phoneShell.css";
import "./features/shared/state.css";
import "./features/shared/table.css";
import "./features/shared/panel.css";
import "./features/shared/share.css";
import "./features/shared/mapPage.css";
import "./features/shared/mapCards.css";
import "./features/map/map.css";
import "./features/map/liveMap.css";
import "./features/map/vehiclePanel.css";
import "./features/vehicles/vehicleCards.css";
import "./features/vehicles/vehicleRows.css";
import "./features/vehicles/myVehicle.css";
import "./features/sos/sos.css";
import "./features/sos/sosBand.css";
import "./features/trips/driverTrip.css";
import "./features/history/history.css";
import "./features/routes/routes.css";
import "./features/routes/routeSearch.css";
import "./features/routes/routePlanMap.css";
import "./features/alerts/alerts.css";
import "./features/alerts/alertSheet.css";
import "./features/alerts/alertRow.css";
import "./features/alerts/bell.css";
import "./features/shared/people.css";
import "./features/customers/customers.css";
import "./features/users/users.css";
import "./features/account/account.css";
import "./features/assistant/assistant.css";
import "./features/signup/signup.css";
import "./features/signup/signupCard.css";
import "./features/subscription/subscription.css";
import "./shell/tabbar.css";
import "./shell/sideMenu.css";
import "./shell/glassSurfaces.css";
import "./features/shared/compactTable.css";
import "./features/shared/dialog.css";
import "./features/shared/mapWindow.css";
import "./features/trips/trips.css";
import "./features/trips/ways.css";
import "./features/map/mapGlass.css";
import "./features/map/vehicleCard.css";
import "./features/opening/opening.css";
import "./features/opening/openingLogo.css";
import "./features/welcome/welcome.css";
import "./features/welcome/stepCard.css";
import { App } from "./App";
import { Entrance } from "./features/welcome/Entrance";
import { LanguageProvider, savedLanguage } from "./features/shared/language";
import { PLANS_URL } from "./features/signup/plans";
import { SignupPage, planFrom } from "./features/signup/SignupPage";
import { oidcConfig } from "./auth/oidcConfig";
import { loadConfig } from "./config/runtimeConfig";
import { initSentry } from "./observability/sentry";
import { SHELL_TEXTS } from "./shell/texts";
import { setApiBaseUrl } from "./services/apiClient";
import { queryClient } from "./services/queryClient";

async function start() {
  // Reuse the Android Tauri check so CSS can turn off map blur on that WebView only (FTW-223).
  if (isTauri() && import.meta.env.TAURI_ANDROID === true) {
    document.documentElement.dataset.tauriAndroid = "true";
  }
  // The URLs of each environment are read before the first render.
  const config = await loadConfig();
  setApiBaseUrl(config.apiBaseUrl, config.wsBaseUrl);
  initSentry(config);

  // The sign-up page is public: it is not wrapped by the Keycloak auto sign-in (FTW-185).
  const signup = window.location.pathname.endsWith("/signup");
  const plan = planFrom(window.location.search);
  if (signup && plan === null) {
    // There is no sign-up without a plan: back to the plans of the landing.
    window.location.replace(PLANS_URL);
    return;
  }

  createRoot(document.getElementById("root")!).render(
    <StrictMode>
      {/* Reports render errors to Sentry; a no-op when Sentry is off. */}
      <ErrorBoundary fallback={<p role="alert">{SHELL_TEXTS[savedLanguage()].crashed}</p>}>
        <QueryClientProvider client={queryClient}>
          {signup && plan ? (
            <SignupPage plan={plan} />
          ) : (
            <AuthProvider {...oidcConfig(config, window.location.origin, import.meta.env.BASE_URL)}>
              <LanguageProvider>
                <Entrance>
                  <App />
                </Entrance>
              </LanguageProvider>
            </AuthProvider>
          )}
        </QueryClientProvider>
      </ErrorBoundary>
    </StrictMode>,
  );
}

void start();
