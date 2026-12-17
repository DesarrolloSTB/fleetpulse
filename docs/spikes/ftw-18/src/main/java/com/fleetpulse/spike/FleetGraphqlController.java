package com.fleetpulse.spike;

import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/** GraphQL: fleetSummary query, open GraphiQL at /graphiql. */
@Controller
public class FleetGraphqlController {

    record FleetSummary(int total, int online, int offline) {}

    @QueryMapping
    FleetSummary fleetSummary() {
        return new FleetSummary(3, 2, 1);
    }
}
