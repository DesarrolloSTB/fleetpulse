// Smoke test of the FleetPulse CMS (FTW-58). Run it against a running CMS:
//   node scripts/smoke.mjs http://localhost:1337
// With a second URL it also prints both hero titles, to check that QA and
// PROD are separate (change the title in one admin panel, then run it):
//   node scripts/smoke.mjs http://localhost:1337 http://localhost:1338

const [baseUrl = 'http://localhost:1337', otherUrl] = process.argv.slice(2);

const expected = {
  'problem-solutions': 3,
  features: 6,
  audiences: 3,
  platforms: 3,
  plans: 3,
  'gps-options': 3,
  faqs: 3,
  'legal-pages': 2,
};

let failed = 0;
function check(ok, message) {
  console.log(`${ok ? 'PASS' : 'FAIL'}  ${message}`);
  if (!ok) failed += 1;
}

async function getJson(url) {
  const res = await fetch(url);
  return { status: res.status, body: res.ok ? await res.json() : null };
}

const health = await fetch(`${baseUrl}/_health`);
check(health.status === 204, `GET /_health answers 204 (got ${health.status})`);

for (const single of ['site-setting', 'hero', 'landing-page']) {
  const { status, body } = await getJson(`${baseUrl}/api/${single}?populate=*`);
  check(status === 200 && body?.data, `GET /api/${single} is public and has content (${status})`);
}

for (const [plural, count] of Object.entries(expected)) {
  // legal-pages has no "order" field.
  const query = plural === 'legal-pages' ? '' : '?sort=order:asc';
  const { status, body } = await getJson(`${baseUrl}/api/${plural}${query}`);
  const total = body?.meta?.pagination?.total;
  check(status === 200 && total >= count, `GET /api/${plural} returns at least ${count} entries (got ${total ?? status})`);
}

const write = await fetch(`${baseUrl}/api/plans`, {
  method: 'POST',
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify({ data: { name: 'Hacked' } }),
});
check(write.status === 403, `POST /api/plans without login is denied with 403 (got ${write.status})`);

function sanitizeLogValue(value) {
  return String(value ?? '').replace(/[\r\n\u0000-\u001f\u007f]/g, ' ');
}

if (otherUrl) {
  const a = sanitizeLogValue((await getJson(`${baseUrl}/api/hero`)).body?.data?.title);
  const b = sanitizeLogValue((await getJson(`${otherUrl}/api/hero`)).body?.data?.title);
  console.log(`\nHero title in ${baseUrl}: "${a}"`);
  console.log(`Hero title in ${otherUrl}: "${b}"`);
  console.log(a === b ? 'Same title: change it in one admin panel and run again.' : 'Different titles: the two CMS are separate.');
}

console.log(failed === 0 ? '\nAll checks passed.' : `\n${failed} check(s) failed.`);
process.exit(failed === 0 ? 0 : 1);
