// Sentry (FTW-221), errors only. The Layout writes the settings in <body>; without a DSN nothing is loaded.
const { sentryDsn, sentryEnvironment } = document.body.dataset;
if (sentryDsn) {
  // The SDK waits for the page, so it does not slow it down. The errors before that are kept here.
  const early: unknown[] = [];
  const keep = ({ error }: ErrorEvent) => {
    if (error) early.push(error);
  };
  addEventListener("error", keep);
  addEventListener("load", async () => {
    const { captureException, init } = await import("@sentry/browser");
    init({
      dsn: sentryDsn,
      environment: sentryEnvironment,
      sendDefaultPii: false,
      tracesSampleRate: 0,
      maxBreadcrumbs: 0,
      beforeSend(event) {
        // Only the page: no query, no headers.
        event.request = { url: location.origin + location.pathname };
        return event;
      },
    });
    removeEventListener("error", keep);
    early.forEach((error) => captureException(error));
  });
}
