// Fake Strapi 5 REST API built from the CMS seed (apps/cms/data/seed.json),
// so the tests use the same texts the real CMS loads.
import seed from "../../cms/data/seed.json";
import type { FetchLike } from "../src/lib/cms";

type Seed = { single: Record<string, unknown>; collections: Record<string, Array<Record<string, unknown>>> };
const data = seed as unknown as Seed;

const PLURAL: Record<string, string> = {
  "problem-solutions": "problem-solution",
  features: "feature",
  audiences: "audience",
  platforms: "platform",
  plans: "plan",
  "gps-options": "gps-option",
  faqs: "faq",
  "blog-posts": "blog-post",
  "legal-pages": "legal-page",
};

export function strapiMock(options: { failing?: string[] } = {}) {
  const calls: string[] = [];
  const fetchImpl: FetchLike = async (input) => {
    calls.push(input);
    const url = new URL(input);
    const name = url.pathname.replace(/^\/api\//, "");
    if (options.failing?.includes(name)) return new Response("boom", { status: 500 });
    if (name in data.single) return Response.json({ data: data.single[name] });
    const type = PLURAL[name];
    if (!type) return new Response("not found", { status: 404 });
    let items = [...(data.collections[type] ?? [])].reverse(); // unsorted on purpose
    const slug = url.searchParams.get("filters[slug][$eq]");
    if (slug) items = items.filter((i) => i.slug === slug);
    return Response.json({ data: items });
  };
  return { fetchImpl, calls };
}
