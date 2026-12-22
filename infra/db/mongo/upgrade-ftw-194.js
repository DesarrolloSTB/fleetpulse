// =============================================================================
// FTW-194: unique point index for an existing database
// 10-init-mongo.js only runs on an empty volume, so QA and PROD apply the same
// index with this script. It can run again: createIndex with the same name and
// the same fields does nothing.
//   mongosh "<root uri>" --file upgrade-ftw-194.js
// =============================================================================

const fleetDb = db.getSiblingDB("fleetpulse");

// Points saved twice before FTW-194 would stop the unique index: keep one of each.
let removed = 0;
fleetDb.positions.aggregate([
  { $group: { _id: { vehicleId: "$vehicleId", time: "$time" }, ids: { $push: "$_id" } } },
  { $match: { "ids.1": { $exists: true } } }
], { allowDiskUse: true }).forEach((point) => {
  removed += fleetDb.positions.deleteMany({ _id: { $in: point.ids.slice(1) } }).deletedCount;
});
print(`Repeated points removed: ${removed}`);

// One point per vehicle and capture time: a retried point must not duplicate the history
fleetDb.positions.createIndex(
  { vehicleId: 1, time: 1 },
  { name: "uniq_positions_vehicle_time", unique: true }
);
