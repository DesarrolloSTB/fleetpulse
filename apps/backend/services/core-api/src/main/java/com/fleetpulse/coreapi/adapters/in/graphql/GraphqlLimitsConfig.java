package com.fleetpulse.coreapi.adapters.in.graphql;

import graphql.analysis.MaxQueryComplexityInstrumentation;
import java.util.List;
import org.springframework.boot.graphql.autoconfigure.GraphQlSourceBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * FTW-44: aliases can repeat a query many times in one request, so the endpoint caps
 * the complexity of every request with what graphql-java already has. Each query costs
 * 20 plus its fields, so one request runs at most four: the gateway limits requests,
 * not the queries inside one.
 */
@Configuration(proxyBeanMethods = false)
class GraphqlLimitsConfig {

    static final int MAX_COMPLEXITY = 100;
    static final int QUERY_COST = 20;

    @Bean
    GraphQlSourceBuilderCustomizer maxQueryComplexity() {
        return builder -> builder.instrumentation(List.of(new MaxQueryComplexityInstrumentation(MAX_COMPLEXITY,
                (field, children) -> children + ("Query".equals(field.getParentType().getName()) ? QUERY_COST : 1))));
    }
}