package com.fleetpulse.assistant.adapters.security;

import com.fleetpulse.websecurity.JsonAccessDeniedHandler;
import com.fleetpulse.websecurity.JsonAuthenticationEntryPoint;
import com.fleetpulse.websecurity.KeycloakRolesConverter;
import com.fleetpulse.websecurity.WebSecuritySupport;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Security of the whole assistant service (FTW-78): every route needs a valid Keycloak JWT,
 * except the health check used by the load balancer.
 *
 * <p>The API gateway already checks the token (FTW-50). The assistant checks it again (defense
 * in depth), so a request that skips the gateway is still rejected. Method security is on for
 * the {@code @PreAuthorize} role rules of the contract ({@code x-roles}).
 */
@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
@Import(WebSecuritySupport.class)
class SecurityConfig {

    /** Paths without a Keycloak token. */
    static final String[] PUBLIC_PATHS = {
        "/actuator/health", "/actuator/health/**"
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
                // No CORS here: browsers only reach the assistant through the API gateway, which
                // answers CORS for every route.
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers(PUBLIC_PATHS).permitAll()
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
