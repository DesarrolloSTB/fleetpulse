'use strict';

const seed = require('../data/seed.json');

// Texts that the editors own from the first day: "replace" never touches them.
const KEEP = ['blog-post', 'legal-page'];

const documents = (strapi, type) => strapi.documents(`api::${type}.${type}`);

/** Creates the content of data/seed.json. */
async function loadSeed(strapi, skip = []) {
  for (const [type, data] of Object.entries(seed.single)) {
    await documents(strapi, type).create({ data });
  }
  for (const [type, items] of Object.entries(seed.collections)) {
    if (skip.includes(type)) continue;
    for (const data of items) {
      await documents(strapi, type).create({ data, status: 'published' });
    }
  }
}

/** Deletes the landing content of this environment and loads the seed again. */
async function replaceContent(strapi) {
  const types = [...Object.keys(seed.single), ...Object.keys(seed.collections)];
  for (const type of types.filter((t) => !KEEP.includes(t))) {
    for (const { documentId } of await documents(strapi, type).findMany({ limit: -1 })) {
      await documents(strapi, type).delete({ documentId });
    }
  }
  await loadSeed(strapi, KEEP);
}

module.exports = { loadSeed, replaceContent };
