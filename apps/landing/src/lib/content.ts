// Loads all the content of the landing from the CMS (FTW-58 models) and prepares it for the pages.
import type { CmsClient } from "./cms";
import type {
  Audience,
  Faq,
  Feature,
  GpsOption,
  Hero,
  LandingContent,
  LandingPage,
  LegalPage,
  Plan,
  Platform,
  ProblemSolution,
  SiteSetting,
} from "./types";

/** Strapi 5 REST paths. Components are not returned unless they are populated. */
export const CMS_PATHS = {
  site:
    "/api/site-setting?populate[menuLinks]=true&populate[formName]=true&populate[formCompany]=true" +
    "&populate[formEmail]=true&populate[formVehicles]=true&populate[formMessage]=true" +
    "&populate[footerColumns][populate][links]=true",
  hero: "/api/hero?populate=*",
  page: "/api/landing-page?populate=*",
  problems: "/api/problem-solutions?sort=order:asc&pagination[pageSize]=100",
  features: "/api/features?sort=order:asc&pagination[pageSize]=100",
  audiences: "/api/audiences?sort=order:asc&pagination[pageSize]=100",
  platforms: "/api/platforms?sort=order:asc&pagination[pageSize]=100",
  plans: "/api/plans?sort=order:asc&populate[features]=true&pagination[pageSize]=100",
  gpsOptions: "/api/gps-options?sort=order:asc&pagination[pageSize]=100",
  faqs: "/api/faqs?sort=order:asc&pagination[pageSize]=100",
} as const;

export const LEGAL_SLUGS = new Set(["privacy-policy", "terms-of-use"]);

export const legalPagePath = (slug: string) =>
  `/api/legal-pages?filters[slug][$eq]=${encodeURIComponent(slug)}&pagination[pageSize]=1`;

/** Sorts by `order` (items without order go last). The CMS already sorts; this is a safety net. */
export function byOrder<T extends { order?: number | null }>(items: T[] | null | undefined): T[] {
  return [...(items ?? [])].sort((a, b) => (a.order ?? Number.MAX_SAFE_INTEGER) - (b.order ?? Number.MAX_SAFE_INTEGER));
}

export async function loadLandingContent(cms: CmsClient): Promise<LandingContent> {
  const errors: string[] = [];

  async function safe<T>(name: string, path: string, empty: T): Promise<T> {
    try {
      return ((await cms.get<T>(path)) ?? empty) as T;
    } catch (err) {
      errors.push(name);
      console.error(`[landing] CMS ${name}: ${(err as Error).message}`);
      return empty;
    }
  }

  const [site, hero, page, problems, features, audiences, platforms, plans, gpsOptions, faqs] = await Promise.all([
    safe<SiteSetting | null>("site-setting", CMS_PATHS.site, null),
    safe<Hero | null>("hero", CMS_PATHS.hero, null),
    safe<LandingPage | null>("landing-page", CMS_PATHS.page, null),
    safe<ProblemSolution[]>("problem-solutions", CMS_PATHS.problems, []),
    safe<Feature[]>("features", CMS_PATHS.features, []),
    safe<Audience[]>("audiences", CMS_PATHS.audiences, []),
    safe<Platform[]>("platforms", CMS_PATHS.platforms, []),
    safe<Plan[]>("plans", CMS_PATHS.plans, []),
    safe<GpsOption[]>("gps-options", CMS_PATHS.gpsOptions, []),
    safe<Faq[]>("faqs", CMS_PATHS.faqs, []),
  ]);

  return {
    site,
    hero,
    page,
    problems: byOrder(problems),
    features: byOrder(features),
    audiences: byOrder(audiences),
    platforms: byOrder(platforms),
    plans: byOrder(plans),
    gpsOptions: byOrder(gpsOptions),
    faqs: byOrder(faqs),
    errors,
  };
}

/** Returns the legal page with that slug, or null when it does not exist. Throws if the CMS fails. */
export async function loadLegalPage(cms: CmsClient, slug: string): Promise<LegalPage | null> {
  if (!LEGAL_SLUGS.has(slug)) return null;
  const items = await cms.get<LegalPage[]>(legalPagePath(slug));
  return items?.[0] ?? null;
}
