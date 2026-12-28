package com.fleetpulse.gpsgateway;

import com.fleetpulse.websecurity.RequestIdFilter;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

@SpringBootApplication
@Import(RequestIdFilter.class)
public class GpsGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(GpsGatewayApplication.class, args);
    }
}
