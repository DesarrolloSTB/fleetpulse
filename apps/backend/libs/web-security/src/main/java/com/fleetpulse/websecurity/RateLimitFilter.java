package com.fleetpulse.websecurity;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.security.Principal;
import java.time.Clock;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.PathContainer;
import org.springframework.http.server.RequestPath;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

/**
 * Limit of requests per client and per minute (FTW-318), the one of the Spring gateway (FTW-50) for the
 * traffic that does not pass through it. The counters are in Redis, so all the replicas share them. The
 * first rule that matches the path decides. If Redis is down, the requests pass.
 */
public class RateLimitFilter extends OncePerRequestFilter {

    /** Who has the quota. A request without user or device uses the client IP. */
    public enum Client { IP, USER, DEVICE }

    /** For {@code DEVICE} the IMEI is {@code {imei}} of the path or, without it, the {@code id} parameter. */
    public record Rule(String scope, PathPattern path, int perMinute, Client client) {
        public Rule(String scope, String path, int perMinute, Client client) {
            this(scope, PathPatternParser.defaultInstance.parse(path), perMinute, client);
        }
    }

    private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);
    private static final long WINDOW_SECONDS = 60;

    private final StringRedisTemplate redis;
    private final ApiErrorWriter errors;
    private final int trustedHops;
    private final Clock clock;
    private final List<Rule> rules;

    /** @param trustedHops how many of our proxies add an address to {@code X-Forwarded-For} */
    public RateLimitFilter(StringRedisTemplate redis, ApiErrorWriter errors, int trustedHops, Clock clock,
                           List<Rule> rules) {
        this.redis = redis;
        this.errors = errors;
        this.trustedHops = trustedHops;
        this.clock = clock;
        this.rules = rules;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        // The same path matching as the controllers, so another spelling of a path is not another quota.
        PathContainer path = RequestPath.parse(request.getRequestURI(), request.getContextPath())
                .pathWithinApplication();
        Rule rule = rules.stream().filter(candidate -> candidate.path().matches(path)).findFirst().orElse(null);
        if (rule != null) {
            long now = clock.instant().getEpochSecond();
            long window = now / WINDOW_SECONDS;
            if (count("ratelimit:service:" + rule.scope() + ":" + key(rule, path, request) + ":" + window)
                    > rule.perMinute()) {
                response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf((window + 1) * WINDOW_SECONDS - now));
                errors.write(response, 429, "RATE_LIMITED", "Too many requests, wait a minute and try again");
                return;
            }
        }
        chain.doFilter(request, response);
    }

    private long count(String key) {
        try {
            Long count = redis.opsForValue().increment(key);
            if (count != null && count == 1) {
                redis.expire(key, Duration.ofSeconds(WINDOW_SECONDS));
            }
            return count == null ? 0 : count;
        } catch (RuntimeException e) {
            log.warn("Rate limit without Redis, the request passes: {}", e.toString());
            return 0;
        }
    }

    private String key(Rule rule, PathContainer path, HttpServletRequest request) {
        String device = rule.client() == Client.DEVICE ? device(rule, path, request) : null;
        if (device != null && !device.isBlank()) {
            return "imei:" + safe(device);
        }
        Principal user = rule.client() == Client.USER ? request.getUserPrincipal() : null;
        return user != null ? "user:" + safe(user.getName()) : "ip:" + safe(clientIp(request));
    }

    private static String device(Rule rule, PathContainer path, HttpServletRequest request) {
        String imei = rule.path().matchAndExtract(path).getUriVariables().get("imei");
        return imei != null ? imei : request.getParameter("id");
    }

    /** Each proxy adds one address at the end, so what the client writes is always before our own addresses. */
    private String clientIp(HttpServletRequest request) {
        List<String> addresses = Collections.list(request.getHeaders("X-Forwarded-For")).stream()
                .flatMap(header -> List.of(header.split(",")).stream()).map(String::trim).toList();
        return addresses.isEmpty() || trustedHops < 1 ? request.getRemoteAddr()
                : addresses.get(Math.max(0, addresses.size() - trustedHops));
    }

    /** A client cannot write strange or very long keys in Redis. */
    private static String safe(String value) {
        String clean = value.replaceAll("[^A-Za-z0-9:._-]", "_");
        return clean.length() > 80 ? clean.substring(0, 80) : clean;
    }
}
