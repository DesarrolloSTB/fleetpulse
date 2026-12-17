// Application user for MongoDB. Runs once, after 10-init-mongo.js.
// The root user is only for administration; the services use this readWrite user.
const appDb = db.getSiblingDB("fleetpulse");
const appUser = process.env.MONGO_APP_USERNAME;
const appPassword = process.env.MONGO_APP_PASSWORD;

if (!appUser || !appPassword) {
  throw new Error("MONGO_APP_USERNAME or MONGO_APP_PASSWORD is not set; check infra/.env");
}

if (!appDb.getUser(appUser)) {
  appDb.createUser({ user: appUser, pwd: appPassword, roles: [{ role: "readWrite", db: "fleetpulse" }] });
}
