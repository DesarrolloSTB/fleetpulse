// =============================================================================
// FleetPulseWeb - MongoDB Initialization (GPS Position History)
// Jira: FTW-6 · Confluence: 5.2 MongoDB telemetry schema and indexes
// Per-plan retention (Personal 7d, Fleet 30d, Business 90d max) is enforced via
// `expiresAt` (BSON Date computed by core-api/gps-gateway) + TTL index
// `expireAfterSeconds: 0`.
// QA and PROD run it again with a deploy that changes the validator:
//   mongosh "<root uri>" --file 10-init-mongo.js
// =============================================================================

const fleetDb = db.getSiblingDB("fleetpulse");
const existing = fleetDb.getCollectionNames();

const validator = {
  $jsonSchema: {
    bsonType: "object",
    required: [
      "accountId",
      "vehicleId",
      "imei",
      "time",
      "expiresAt",
      "location",
      "source"
    ],
    properties: {
      accountId: { bsonType: "string", minLength: 1 },
      vehicleId: { bsonType: "string", minLength: 1 },
      imei: { bsonType: "string", minLength: 1 },
      time: { bsonType: "date" },
      expiresAt: { bsonType: "date" },
      location: {
        bsonType: "object",
        required: ["type", "coordinates"],
        properties: {
          type: { enum: ["Point"] },
          coordinates: {
            bsonType: "array",
            minItems: 2,
            maxItems: 2,
            items: { bsonType: ["double", "int"] }
          }
        }
      },
      speed: { bsonType: ["double", "int", "null"] },
      heading: { bsonType: ["double", "int", "null"] },
      ignition: { bsonType: ["bool", "null"] },
      battery: { bsonType: ["double", "int", "null"] },
      source: { enum: ["PHONE", "GPS_DEVICE", "GT06", "OSMAND"] }
    }
  }
};

// This script can run again on an existing database: it updates the validator and keeps the data.
if (existing.includes("positions")) {
  fleetDb.runCommand({ collMod: "positions", validator });
} else {
  fleetDb.createCollection("positions", { validator });
}

// Route history per account and vehicle
fleetDb.positions.createIndex(
  { accountId: 1, vehicleId: 1, time: -1 },
  { name: "idx_positions_account_vehicle_time" }
);

// One point per vehicle and capture time: a retried point must not duplicate the history
fleetDb.positions.createIndex(
  { vehicleId: 1, time: 1 },
  { name: "uniq_positions_vehicle_time", unique: true }
);

// Geospatial queries
fleetDb.positions.createIndex(
  { location: "2dsphere" },
  { name: "idx_positions_location_2dsphere" }
);

// Per-plan TTL (7, 30, or 90 days max) using precomputed expiresAt
fleetDb.positions.createIndex(
  { expiresAt: 1 },
  { name: "ttl_positions_expires_at", expireAfterSeconds: 0 }
);
