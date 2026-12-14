import * as Sentry from "@sentry/react";
import type { FleetConfig } from "../config/runtimeConfig";

/** Drops the query string: /app/callback carries the OIDC `code` and `state`. */
export function withoutQuery<T extends string | undefined>(url: T): T {
  return (typeof url === "string" ? url.split("?")[0] : url) as T;
}

/**
 * Starts Sentry (FTW-63) when the environment has a DSN. Without one (local, tests) nothing is
 * sent and the SDK is never initialised. Returns whether Sentry is on.
 */
export function initSentry(config: Pick<FleetConfig, "sentryDsn" | "sentryEnvironment">): boolean {
  if (config.sentryDsn === "") return false;
  Sentry.init({
    dsn: config.sentryDsn,
    environment: config.sentryEnvironment,
    // Errors only: no performance tracing or session replay yet.
    tracesSampleRate: 0,
    // Never attach IP addresses, cookies or request bodies.
    sendDefaultPii: false,
    beforeSend(event) {
      if (event.request?.url) event.request.url = withoutQuery(event.request.url);
      return event;
    },
    beforeBreadcrumb(breadcrumb) {
      const data = breadcrumb.data;
      if (data) {
        for (const key of ["url", "from", "to"]) {
          if (typeof data[key] === "string") data[key] = withoutQuery(data[key] as string);
        }
      }
      return breadcrumb;
    },
  });
  return true;
}
