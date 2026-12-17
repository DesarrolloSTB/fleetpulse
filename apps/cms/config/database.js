const fs = require('fs');
const path = require('path');

// DATABASE_SSL_CA accepts either the PEM content (a compose/infra secret) or a
// path to the CA file mounted in the container (the RDS global bundle).
function readSslCa(value) {
  if (!value) return undefined;
  if (value.includes('-----BEGIN CERTIFICATE-----')) {
    return value.replace(/\\n/g, '\n');
  }
  return fs.readFileSync(value, 'utf8');
}

// Local: SQLite file (no container needed). QA and PROD: PostgreSQL database
// "fleetpulse_cms", separate from the business data (FTW-58).
module.exports = ({ env }) => {
  const client = env('DATABASE_CLIENT', 'sqlite');

  if (client === 'postgres') {
    const sslEnabled = env.bool('DATABASE_SSL', false);
    const ca = sslEnabled ? readSslCa(env('DATABASE_SSL_CA')) : undefined;
    return {
      connection: {
        client: 'postgres',
        connection: {
          host: env('DATABASE_HOST', 'localhost'),
          port: env.int('DATABASE_PORT', 5432),
          database: env('DATABASE_NAME', 'fleetpulse_cms'),
          user: env('DATABASE_USERNAME', 'fleetpulse'),
          password: env('DATABASE_PASSWORD', ''),
          // RDS in AWS forces TLS; its CA is not in the Node.js trust store, so
          // pass it in DATABASE_SSL_CA. Without the CA, set
          // DATABASE_SSL_REJECT_UNAUTHORIZED=false to accept the RDS certificate.
          ssl: sslEnabled
            ? {
                rejectUnauthorized: env.bool('DATABASE_SSL_REJECT_UNAUTHORIZED', true),
                ...(ca ? { ca } : {}),
              }
            : false,
          schema: env('DATABASE_SCHEMA', 'public'),
        },
        pool: { min: env.int('DATABASE_POOL_MIN', 0), max: env.int('DATABASE_POOL_MAX', 5) },
      },
    };
  }

  return {
    connection: {
      client: 'sqlite',
      connection: {
        filename: path.join(__dirname, '..', env('DATABASE_FILENAME', '.tmp/data.db')),
      },
      useNullAsDefault: true,
    },
  };
};
