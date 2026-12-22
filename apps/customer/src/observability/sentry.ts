import * as Sentry from "@sentry/react";

function cleanPath(value: string) {
  return value.replace(/[?#].*$/, "").replace(/(\/track\/)[^/\s]+/g, "$1[redacted]");
}

export function initSentry(config?: { sentryDsn?: string; sentryEnvironment?: string }) {
  const dsn = config?.sentryDsn ?? import.meta.env.VITE_SENTRY_DSN;
  if (!dsn) return;

  Sentry.init({
    dsn,
    environment: config?.sentryEnvironment || import.meta.env.VITE_SENTRY_ENVIRONMENT || import.meta.env.MODE,
    sendDefaultPii: false,
    tracesSampleRate: 0,
    maxBreadcrumbs: 0,
    beforeSend(event) {
      if (event.request?.url) event.request.url = cleanPath(event.request.url);
      if (event.request) {
        delete event.request.headers;
        delete event.request.query_string;
      }
      if (event.transaction) event.transaction = cleanPath(event.transaction);
      delete event.breadcrumbs;
      return event;
    },
  });
}
