'use strict';

// Replaces the landing texts of an environment with data/seed.json (FTW-237).
// Run it by hand once after a deploy that changes the seed:
//   docker compose exec cms node scripts/replace-content.js
// It deletes what an editor changed in the panel. Legal pages and blog posts stay.
const { createStrapi } = require('@strapi/strapi');
const { replaceContent } = require('../src/seed');

async function main() {
  const strapi = await createStrapi().load();
  await strapi.db.transaction(() => replaceContent(strapi));
  strapi.log.info('[cms] Landing content replaced with data/seed.json');
  await strapi.destroy();
}

main().then(
  () => process.exit(0),
  (err) => {
    console.error(err);
    process.exit(1);
  },
);
