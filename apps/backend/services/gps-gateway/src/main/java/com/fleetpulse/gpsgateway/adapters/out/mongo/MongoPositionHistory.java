package com.fleetpulse.gpsgateway.adapters.out.mongo;

import com.fleetpulse.gpsgateway.application.port.out.SavePositionPort;
import com.fleetpulse.gpsgateway.domain.device.DeviceIdentity;
import com.fleetpulse.gpsgateway.domain.position.Position;
import com.mongodb.ErrorCategory;
import com.mongodb.MongoWriteException;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Repository;

/** Documents of the {@code positions} collection (infra/db/mongo/10-init-mongo.js). */
@Repository
class MongoPositionHistory implements SavePositionPort {
    private final MongoTemplate mongo;

    MongoPositionHistory(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    @Override
    public void save(DeviceIdentity device, Position position, Instant expiresAt) {
        try {
            mongo.getCollection("positions").insertOne(new Document()
                    .append("accountId", device.accountId().toString())
                    .append("vehicleId", device.vehicleId().toString())
                    .append("imei", position.imei())
                    .append("time", Date.from(position.recordedAt()))
                    .append("expiresAt", Date.from(expiresAt))
                    // GeoJSON order: longitude first.
                    .append("location", new Document("type", "Point")
                            .append("coordinates", List.of(position.lon(), position.lat())))
                    .append("speed", position.speedKmh())
                    .append("heading", position.bearing())
                    .append("ignition", position.ignition())
                    .append("satellites", position.satellites())
                    .append("accuracy", position.accuracy())
                    .append("source", device.type()));
        } catch (MongoWriteException duplicate) {
            // A retried point has the same vehicle and capture time: the first document stays.
            if (duplicate.getError().getCategory() != ErrorCategory.DUPLICATE_KEY) {
                throw duplicate;
            }
        }
    }
}
