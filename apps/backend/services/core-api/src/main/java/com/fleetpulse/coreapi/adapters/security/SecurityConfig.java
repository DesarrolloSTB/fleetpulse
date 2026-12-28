package com.fleetpulse.coreapi.adapters.security;

import com.fleetpulse.websecurity.JsonAccessDeniedHandler;
import com.fleetpulse.websecurity.JsonAuthenticationEntryPoint;
import com.fleetpulse.websecurity.KeycloakRolesConverter;
import com.fleetpulse.websecurity.WebSecuritySupport;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Security of the whole core-api (FTW-56): every route needs a valid Keycloak JWT, except the
 * health check used by the load balancer.
 *
 * <p>The API gateway already checks the token (FTW-50). core-api checks it again (defense in
 * depth), so a request that skips the gateway is still rejected.
 */
@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
@Import(WebSecuritySupport.class)
class SecurityConfig {

    /**
     * Paths without a Keycloak token. Same list as the API gateway
     * ({@code fleetpulse.gateway.security.public-paths}): the customer tracking link, OsmAnd
     * ingestion and public positions check their own token or IMEI in core-api (contract
     * {@code paths/public.yaml} and {@code paths/devices.yaml}). The {@code /ws} handshake cannot
     * carry a bearer header from a browser: the token is checked on the STOMP CONNECT (FTW-60).
     */
    static final String[] PUBLIC_PATHS = {
        "/actuator/health", "/actuator/health/**",
        "/api/v1/plans",
        "/api/v1/signup",
        // Stripe calls the signed webhook without a Keycloak token (FTW-77).
        "/api/v1/webhooks/payments",
        "/api/public/**", "/api/osmand", "/api/osmand/**", "/api/positions",
        "/ws", "/ws/**"
    };

    @Bean
    SecurityFilterChain apiSecurityFilterChain(HttpSecurity http, JwtAuthenticationConverter keycloakJwtConverter,
                                           JsonAuthenticationEntryPoint unauthorized,
                                           JsonAccessDeniedHandler forbidden) throws Exception {
        return http
                // Stateless bearer-token API: no cookies, so no CSRF token, login form or session.
                .csrf(csrf -> csrf.disable())
                .httpBasic(basic -> basic.disable())
                .formLogin(form -> form.disable())
                .logout(logout -> logout.disable())
                .requestCache(cache -> cache.disable())
                // CORS before authentication, so a browser preflight never needs a token.
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers(PUBLIC_PATHS).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/docs", "/api/docs/**").permitAll()
                        .requestMatchers("/api/internal/**").hasRole("SCHEDULER")
                        .anyRequest().authenticated())
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(unauthorized)
                        .accessDeniedHandler(forbidden))
                .oauth2ResourceServer(server -> server
                        .authenticationEntryPoint(unauthorized)
                        .accessDeniedHandler(forbidden)
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(keycloakJwtConverter)))
                .build();
    }

    /** Keycloak user id ({@code sub}) as the principal name and the realm roles as authorities. */
    @Bean
    JwtAuthenticationConverter keycloakJwtConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setPrincipalClaimName(JwtClaimNames.SUB);
        converter.setJwtGrantedAuthoritiesConverter(new KeycloakRolesConverter());
        return converter;
    }
}
