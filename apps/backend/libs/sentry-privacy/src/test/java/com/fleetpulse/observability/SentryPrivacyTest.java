package com.fleetpulse.observability;

import io.sentry.Breadcrumb;
import io.sentry.Hint;
import io.sentry.SentryEvent;
import io.sentry.SentryOptions;
import io.sentry.protocol.Request;
import io.sentry.spring.boot4.SentryAutoConfiguration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.junit.jupiter.api.Assertions.*;

class SentryPrivacyTest {
    @Test
    void removesTrackingCredentialsFromErrors() {
        var request = new Request();
        request.setUrl("https://example.test/api/public/track/private?secret=1");
        request.setHeaders(Map.of("X-Tracker-Token", "private"));
        request.setQueryString("secret=1");
        var event = new SentryEvent();
        event.setRequest(request);
        event.setTransaction("GET /api/public/track/private");
        event.addBreadcrumb(new Breadcrumb("private"));

        new SentryPrivacy().scrubTrackingData().execute(event, new Hint());

        assertEquals("https://example.test/api/public/track/[redacted]", request.getUrl());
        assertEquals("GET /api/public/track/[redacted]", event.getTransaction());
        assertNull(request.getQueryString());
        assertNull(request.getHeaders());
        assertNull(event.getBreadcrumbs());
    }

    @Test
    void sentryUsesTheFilterOfTheLibrary() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(SentryPrivacy.class, SentryAutoConfiguration.class))
                .withPropertyValues("sentry.dsn=http://key@localhost:1/1")
                .run(context -> assertSame(context.getBean(SentryOptions.BeforeSendCallback.class),
                        context.getBean(SentryOptions.class).getBeforeSend()));
    }
}
