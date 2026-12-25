package com.fleetpulse.coreapi.adapters.in.graphql;

import com.fleetpulse.coreapi.application.usecase.GetVehicleHistoryUseCase.HistoryRejected;
import graphql.GraphQLError;
import java.time.format.DateTimeParseException;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.graphql.data.method.annotation.GraphQlExceptionHandler;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ControllerAdvice;

/**
 * FTW-44: GraphQL errors never show SQL, class names or stack traces. Every error
 * carries a safe code (NOT_FOUND, BAD_REQUEST, FORBIDDEN, INTERNAL) with the same
 * meaning the REST error bodies use. Unexpected exceptions are logged, not answered.
 */
@ControllerAdvice
class GraphqlErrors {

    private static final Logger log = LoggerFactory.getLogger(GraphqlErrors.class);

    @GraphQlExceptionHandler
    GraphQLError accessDenied(AccessDeniedException error) {
        return error("FORBIDDEN", "Your role does not allow this action");
    }

    @GraphQlExceptionHandler
    GraphQLError historyRejected(HistoryRejected error) {
        return switch (error.reason) {
            case VEHICLE_NOT_FOUND -> error("NOT_FOUND", "Vehicle not found");
            case INVALID_HISTORY_RANGE, HISTORY_RANGE_TOO_LARGE -> error("BAD_REQUEST", "Invalid history range");
            case NO_ACCOUNT, HISTORY_FORBIDDEN, HISTORY_OUTSIDE_PLAN -> error("FORBIDDEN", "You cannot read this history");
        };
    }

    @GraphQlExceptionHandler
    GraphQLError invalidValue(IllegalArgumentException error) {
        return error("BAD_REQUEST", "Invalid value in the query");
    }

    @GraphQlExceptionHandler
    GraphQLError invalidDate(DateTimeParseException error) {
        return error("BAD_REQUEST", "Invalid date in the query");
    }

    @GraphQlExceptionHandler
    GraphQLError unexpected(Exception error) {
        log.error("Unhandled GraphQL error", error);
        return error("INTERNAL", "Unexpected error");
    }

    private static GraphQLError error(String code, String message) {
        return GraphQLError.newError().message(message).extensions(Map.of("code", code)).build();
    }
}