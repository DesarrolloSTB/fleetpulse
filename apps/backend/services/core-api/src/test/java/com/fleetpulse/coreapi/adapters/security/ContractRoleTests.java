package com.fleetpulse.coreapi.adapters.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import jakarta.servlet.ServletContext;
import java.io.IOException;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.aopalliance.intercept.MethodInterceptor;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.aop.Advisor;
import org.springframework.aop.framework.Advised;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.util.ReflectionUtils;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:contract-roles")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ContractRoleTests {
    @Autowired RequestMappingHandlerMapping requestMappingHandlerMapping;
    @Autowired ServletContext servletContext;
    @Autowired FilterChainProxy filters;
    @Autowired @Qualifier("preAuthorizeAuthorizationAdvisor") Advisor preAuthorize;
    @MockitoBean JwtDecoder decoder;

    Stream<Arguments> cases() throws IOException {
        var roles = ContractRoles.read().operations();
        return requestMappingHandlerMapping.getHandlerMethods().entrySet().stream().flatMap(entry -> {
            var handler = entry.getValue().createWithResolvedBean();
            Object bean = handler.getBean();
            Class<?> type = AopUtils.getTargetClass(bean);
            Method method = AopUtils.getMostSpecificMethod(handler.getMethod(), type);
            if (!type.getPackageName().equals("com.fleetpulse.coreapi.adapters.in.web")
                    || method.getDeclaringClass() != type) {
                return Stream.empty();
            }
            var allowed = roles.get(method.getName());
            assertThat(allowed).as("x-roles of %s", method).isNotEmpty();
            assertThat(method.isAnnotationPresent(PreAuthorize.class)).as("%s has a role rule", method).isTrue();
            assertThat(((Advised) bean).getAdvisors()).contains(preAuthorize);
            var mapping = entry.getKey();
            var verb = mapping.getMethodsCondition().getMethods().iterator().next().asHttpMethod();
            var path = mapping.getPatternValues().iterator().next().replaceAll("\\{[^}]+}", "1");
            return Stream.of("ACCOUNT_ADMIN", "VEHICLE_OWNER", "DRIVER", "SCHEDULER", "ROLELESS", "ANONYMOUS")
                    .map(role -> Arguments.of(verb, path, method, bean, role, allowed));
        });
    }

    @ParameterizedTest(name = "{0} {1} as {4}")
    @MethodSource("cases")
    void enforcesContract(HttpMethod verb, String path, Method method, Object bean, String role, List<?> allowed)
            throws Exception {
        var request = request(verb, path).buildRequest(servletContext);
        boolean anonymous = role.equals("ANONYMOUS");
        if (!anonymous) {
            var roles = role.equals("ROLELESS") ? List.of() : List.of(role);
            when(decoder.decode("test")).thenReturn(Jwt.withTokenValue("test").header("alg", "RS256")
                    .subject("test").claim("realm_access", Map.of("roles", roles)).build());
            request.addHeader("Authorization", "Bearer test");
        }
        var response = new MockHttpServletResponse();
        // Use the installed advisor and stop before the controller reads arguments or writes data.
        var probe = new ProxyFactory();
        probe.setTarget(AopTestUtils.getUltimateTargetObject(bean));
        probe.setProxyTargetClass(true);
        probe.addAdvisor(preAuthorize);
        probe.addAdvice((MethodInterceptor) invocation -> {
            response.setStatus(204);
            return null;
        });
        Object controller = probe.getProxy();
        ReflectionUtils.makeAccessible(method);
        filters.doFilter(request, response, (req, res) ->
                ReflectionUtils.invokeMethod(method, controller, new Object[method.getParameterCount()]));
        // PAYMENT_GATEWAY authenticates with Stripe-Signature inside the handler, not a Keycloak JWT.
        int expected = allowed.contains("PUBLIC") || allowed.contains("PAYMENT_GATEWAY") || allowed.contains(role)
                ? 204 : anonymous ? 401 : 403;
        assertThat(response.getStatus()).isEqualTo(expected);
    }
}
