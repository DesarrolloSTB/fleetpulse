package com.fleetpulse.websecurity;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;

/**
 * Beans of the JSON 401/403 answers. A service imports it from its security configuration:
 * {@code @Import(WebSecuritySupport.class)}.
 */
@Configuration(proxyBeanMethods = false)
public class WebSecuritySupport {

    @Bean
    ApiErrorWriter apiErrorWriter(ObjectMapper json) {
        return new ApiErrorWriter(json);
    }

    @Bean
    JsonAuthenticationEntryPoint jsonAuthenticationEntryPoint(ApiErrorWriter errors) {
        return new JsonAuthenticationEntryPoint(errors);
    }

    @Bean
    JsonAccessDeniedHandler jsonAccessDeniedHandler(ApiErrorWriter errors) {
        return new JsonAccessDeniedHandler(errors);
    }
}
