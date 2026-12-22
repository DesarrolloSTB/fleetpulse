package com.fleetpulse.observability;

import io.sentry.SentryOptions;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
public class SentryPrivacy {
    @Bean
    SentryOptions.BeforeSendCallback scrubTrackingData() {
        return (event, hint) -> {
            var request = event.getRequest();
            if (request != null) {
                request.setUrl(cleanPath(request.getUrl()));
                request.setHeaders(null);
                request.setQueryString(null);
                request.setFragment(null);
            }
            event.setTransaction(cleanPath(event.getTransaction()));
            // Breadcrumbs can carry raw headers, log messages and earlier request URLs.
            event.setBreadcrumbs(null);
            return event;
        };
    }

    private static @Nullable String cleanPath(@Nullable String value) {
        return value == null ? null : value.split("[?#]", 2)[0]
                .replaceAll("(/track/)[^/\\s]+", "$1[redacted]");
    }
}
