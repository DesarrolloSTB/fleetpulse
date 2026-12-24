package com.fleetpulse.coreapi.domain.trip;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record Trip(UUID id, UUID vehicleId, String vehiclePlate, UUID customerId, String customerName,
                   String origin, String destination, String plannedGeometry, TripStatus status,
                   OffsetDateTime createdAt, @Nullable OffsetDateTime startedAt, @Nullable OffsetDateTime arrivedAt,
                   @Nullable OffsetDateTime endedAt, boolean arrivedFar, double destinationLat, double destinationLon,
                   @Nullable OffsetDateTime nearDestinationSince) {}
