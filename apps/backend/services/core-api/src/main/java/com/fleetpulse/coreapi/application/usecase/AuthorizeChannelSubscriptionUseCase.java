package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.ChannelAccessPort;
import com.fleetpulse.coreapi.application.port.out.VehicleCatalogPort;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Decides if a user may subscribe to a live channel of Confluence 4.7 (FTW-60).
 *
 * <ul>
 *   <li>{@code vehicle.{id}.position} and {@code vehicle.{id}.commands}: users who see the
 *       vehicle in the vehicle list (same rule as REST).</li>
 *   <li>{@code account.{id}.positions}, {@code .alerts} and {@code .engine-requests}: the account
 *       admin. Owners and drivers get their alerts with the alert feature (Sprint 4).</li>
 *   <li>Any other channel: nobody.</li>
 * </ul>
 */
public class AuthorizeChannelSubscriptionUseCase {
    private static final String UUID_PATTERN = "([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})";
    private static final Pattern VEHICLE_CHANNEL = Pattern.compile("vehicle\\." + UUID_PATTERN + "\\.(position|commands)");
    private static final Pattern VEHICLE_ALERTS_CHANNEL = Pattern.compile("vehicle\\." + UUID_PATTERN + "\\.alerts");
    private static final Pattern ACCOUNT_CHANNEL =
            Pattern.compile("account\\." + UUID_PATTERN + "\\.(positions|alerts|engine-requests)");

    private final VehicleCatalogPort vehicleCatalog;
    private final ChannelAccessPort channelAccess;

    public AuthorizeChannelSubscriptionUseCase(VehicleCatalogPort vehicleCatalog, ChannelAccessPort channelAccess) {
        this.vehicleCatalog = vehicleCatalog;
        this.channelAccess = channelAccess;
    }

    public boolean canSubscribe(String subject, String channel) {
        Matcher vehicle = VEHICLE_CHANNEL.matcher(channel);
        if (vehicle.matches()) {
            UUID vehicleId = UUID.fromString(vehicle.group(1));
            return vehicleCatalog.findVisibleTo(subject).stream().anyMatch(v -> v.id().equals(vehicleId));
        }
        Matcher vehicleAlerts = VEHICLE_ALERTS_CHANNEL.matcher(channel);
        if (vehicleAlerts.matches()) {
            return channelAccess.isVehicleOwner(subject, UUID.fromString(vehicleAlerts.group(1)));
        }
        Matcher account = ACCOUNT_CHANNEL.matcher(channel);
        if (account.matches()) {
            return channelAccess.isAccountAdmin(subject, UUID.fromString(account.group(1)));
        }
        return false;
    }
}
