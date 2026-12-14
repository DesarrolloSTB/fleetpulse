'use strict';

const seed = require('../data/seed.json');

// Content types that the landing page reads (FTW-58). The public role can
// only read them: find for every type, findOne for the collection types.
const SINGLE_TYPES = ['site-setting', 'hero', 'landing-page'];
const COLLECTION_TYPES = [
  'problem-solution',
  'feature',
  'audience',
  'platform',
  'plan',
  'gps-option',
  'faq',
  'blog-post',
  'legal-page',
];

async function grantPublicRead(strapi) {
  const role = await strapi.db
    .query('plugin::users-permissions.role')
    .findOne({ where: { type: 'public' } });
  if (!role) return;

  const wanted = [
    ...SINGLE_TYPES.map((t) => `api::${t}.${t}.find`),
    ...COLLECTION_TYPES.flatMap((t) => [`api::${t}.${t}.find`, `api::${t}.${t}.findOne`]),
  ];

  const permissions = strapi.db.query('plugin::users-permissions.permission');
  for (const action of wanted) {
    const exists = await permissions.findOne({ where: { action, role: role.id } });
    if (!exists) {
      await permissions.create({ data: { action, role: role.id } });
    }
  }
}

// Loads data/seed.json only when the CMS is empty, so it never overwrites
// what an editor changed in QA or PROD. Both singles must be empty: if only one
// is, an editor already started from scratch and seeding would duplicate content.
async function seedIfEmpty(strapi) {
  const [siteSettingCount, heroCount] = await Promise.all([
    strapi.documents('api::site-setting.site-setting').count(),
    strapi.documents('api::hero.hero').count(),
  ]);
  if (siteSettingCount > 0 || heroCount > 0) return;

  for (const [type, data] of Object.entries(seed.single)) {
    await strapi.documents(`api::${type}.${type}`).create({ data });
  }
  for (const [type, items] of Object.entries(seed.collections)) {
    for (const data of items) {
      await strapi.documents(`api::${type}.${type}`).create({ data, status: 'published' });
    }
  }
  strapi.log.info('[cms] Seed loaded from data/seed.json');
}

module.exports = {
  register() {},

  async bootstrap({ strapi }) {
    await grantPublicRead(strapi);
    if (process.env.CMS_SEED === 'true') {
      await seedIfEmpty(strapi);
    }
  },
};
