import { defineCollection, z } from "astro:content";
import localTexts from "./data/landing-texts.json";

// Headless CMS: Strapi 5 REST API. Read only at build time (SSG).
const STRAPI_URL = import.meta.env.STRAPI_URL;

type LandingText = { key: string; text: string };

const landing = defineCollection({
  // Astro 5 Content Loader API: an async function is enough as a loader.
  loader: async () => {
    let items: LandingText[] = localTexts;
    if (STRAPI_URL) {
      const res = await fetch(`${STRAPI_URL}/api/landing-texts`);
      if (!res.ok) throw new Error(`CMS answered ${res.status}`);
      const json = (await res.json()) as { data: LandingText[] };
      items = json.data;
    }
    return items.map((i) => ({ id: i.key, key: i.key, text: i.text }));
  },
  schema: z.object({ key: z.string(), text: z.string() }),
});

export const collections = { landing };
