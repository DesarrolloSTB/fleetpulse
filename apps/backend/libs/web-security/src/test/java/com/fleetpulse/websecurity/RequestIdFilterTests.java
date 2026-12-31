package com.fleetpulse.websecurity;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.HandlerMapping;

class RequestIdFilterTests {

    private final Logger logger = (Logger) LoggerFactory.getLogger(RequestIdFilter.class);
    private final ListAppender<ILoggingEvent> logs = new ListAppender<>();

    @BeforeEach
    void readTheLogs() {
        logs.start();
        logger.addAppender(logs);
    }

    @AfterEach
    void stopReading() {
        logger.detachAppender(logs);
    }

    @Test
    void keepsAValidIdInTheAnswerAndInTheLogs() throws Exception {
        assertThat(call("abc-123_x.y", "/api/v1/me")).isEqualTo("abc-123_x.y");

        assertThat(logs.list).singleElement().satisfies(line ->
                assertThat(line.getMDCPropertyMap()).containsEntry("requestId", "abc-123_x.y"));
        assertThat(MDC.get("requestId")).isNull();
    }

    @Test
    void createsAnIdWhenThereIsNone() throws Exception {
        assertThat(call(null, "/api/v1/me")).matches("[0-9a-f-]{36}");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "a b", "id\nforged line", "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"})
    void replacesAnInvalidId(String invalid) throws Exception {
        assertThat(call(invalid, "/api/v1/me")).matches("[0-9a-f-]{36}");
    }

    @Test
    void doesNotLogTheTokenOfTheLinkOrTheHealthChecks() throws Exception {
        call("id-1", "/api/public/track/secret");
        call("id-2", "/actuator/health");

        assertThat(logs.list).singleElement().satisfies(line -> assertThat(line.getFormattedMessage())
                .contains("route=/api/public/track/{token}").doesNotContain("secret"));
    }

    private static String call(String id, String path) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        request.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, "/api/public/track/{token}");
        if (id != null) {
            request.addHeader("X-Request-Id", id);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        new RequestIdFilter().doFilter(request, response, new MockFilterChain());
        return response.getHeader("X-Request-Id");
    }
}
