# FTW-25 · astro-cms – Astro page with text from a headless CMS

Checklist item: *Hello world in Astro reading one text from a headless CMS*.

```bash
cd spikes/ftw-25/astro-cms
pnpm install --ignore-workspace
pnpm dev        # http://localhost:4321
pnpm build      # static HTML in dist/ (Jamstack, SSG)
```

- Without `STRAPI_URL` the texts come from `src/data/landing-texts.json`.
- With Strapi 5: create the collection type **landing-text** (fields `key`, `text`), add two
  entries with the keys `hero-title` and `hero-text`, allow `find` for the Public role, then
  copy `.env.example` to `.env` and run `pnpm build` again.

Key file: `src/content.config.ts` (Content Loader API). Only the loader changes between Strapi
and Contentful.
