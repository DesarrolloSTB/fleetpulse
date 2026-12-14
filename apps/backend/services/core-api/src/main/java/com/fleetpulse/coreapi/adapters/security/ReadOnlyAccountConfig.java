package com.fleetpulse.coreapi.adapters.security;

import com.fleetpulse.websecurity.ApiErrorWriter;
import com.fleetpulse.coreapi.application.usecase.CheckWriteAccessUseCase;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Runs {@link ReadOnlyAccountInterceptor} on every {@code /api/**} request (FTW-116). */
@Configuration(proxyBeanMethods = false)
class ReadOnlyAccountConfig implements WebMvcConfigurer {

    private final ReadOnlyAccountInterceptor interceptor;

    ReadOnlyAccountConfig(CheckWriteAccessUseCase writeAccess, ApiErrorWriter errors) {
        this.interceptor = new ReadOnlyAccountInterceptor(writeAccess, errors);
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(interceptor).addPathPatterns("/api/**");
    }
}
