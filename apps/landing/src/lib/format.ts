// Pure helpers used by the components. They have unit tests in tests/format.test.ts.
import { runtimeEnv } from "./env";
import type { Block, BlockChild, GpsOption, SiteSetting } from "./types";

const SYMBOLS: Record<string, string> = { USD: "$", EUR: "€" };

/** 8 -> "$8", 12.5 -> "$12.50". Strapi returns decimals as number or string. */
export function formatMoney(value: number | string, currency: string | null | undefined = "USD"): string {
  const n = typeof value === "string" ? Number(value) : value;
  const symbol = SYMBOLS[(currency ?? "USD").toUpperCase()] ?? `${currency} `;
  if (!Number.isFinite(n)) return `${symbol}${value}`;
  return `${symbol}${Number.isInteger(n) ? n : n.toFixed(2)}`;
}

/** GPS option price as in Figma: "$0", "$79 once", "$6 / month". */
export function formatGpsPrice(option: Pick<GpsOption, "price" | "billing">): string {
  const money = formatMoney(option.price);
  if (option.billing === "once") return `${money} once`;
  if (option.billing === "monthly") return `${money} / month`;
  return money;
}

/** Links that leave the site open in a new tab. */
export function isExternal(url: string | null | undefined): boolean {
  return !!url && /^https?:\/\//i.test(url);
}

export type LinkEnv = { APP_URL?: string; APK_URL?: string; CMS_URL?: string };

/**
 * The CMS stores app links as paths (`/app/`, `/app/?plan=fleet`): in QA and PROD Caddy serves the
 * fleet app on /app/ of the same domain. When APP_URL is set (local development, where the fleet
 * app runs on another port), those paths are sent to APP_URL instead.
 */
export function appLink(url: string, env: LinkEnv = runtimeEnv()): string {
  const safe = safeUrl(url);
  const base = env.APP_URL?.trim();
  if (!base || !/^\/app(\/|\?|$)/.test(safe)) return safe;
  const rest = safe.replace(/^\/app\/?/, "");
  return base.replace(/\/+$/, "") + "/" + rest;
}

/** Prefixes relative Strapi media paths (`/uploads/...`) with CMS_URL. */
export function cmsMediaUrl(url: string, env: LinkEnv = runtimeEnv()): string {
  const safe = safeUrl(url);
  if (!safe.startsWith("/")) return safe;
  const base = (env.CMS_URL || "http://localhost:1337").trim().replace(/\/+$/, "");
  return `${base}${safe}`;
}

/** "Sign in" opens the fleet web app. The CMS value wins; APP_URL rewrites /app paths. */
export function signInUrl(site: Pick<SiteSetting, "signInUrl"> | null, env: LinkEnv = runtimeEnv()): string {
  return appLink(site?.signInUrl || "/app/", env);
}

/** "Download" goes to the Android APK (GitHub Release). The CMS value wins. */
export function apkUrl(site: Pick<SiteSetting, "androidDownloadUrl"> | null, env: LinkEnv = runtimeEnv()): string {
  return safeUrl(site?.androidDownloadUrl || env.APK_URL || "https://github.com/sampedro2002/fleetpulse/releases");
}

/** Link of a "Choose plan" button: the app with the chosen plan (the checkout itself is FTW-83). */
export function planUrl(slug: string, site: Pick<SiteSetting, "signInUrl"> | null, env: LinkEnv = runtimeEnv()): string {
  const base = site?.signInUrl || "/app/";
  return appLink(`${base}${base.includes("?") ? "&" : "?"}plan=${encodeURIComponent(slug)}`, env);
}

const ESCAPES: Record<string, string> = { "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" };
export const escapeHtml = (s: string) => s.replace(/[&<>"']/g, (c) => ESCAPES[c]);

/** Only http(s), mailto, relative and anchor links are kept; anything else (javascript:) becomes "#". */
export function safeUrl(url: string): string {
  return /^(https?:|mailto:|\/|#)/i.test(url.trim()) ? url : "#";
}

function renderChildren(children: BlockChild[] | undefined): string {
  return (children ?? [])
    .map((c) => {
      if (c.type === "text") {
        let html = escapeHtml(c.text).replace(/\n/g, "<br>");
        if (c.code) html = `<code>${html}</code>`;
        if (c.bold) html = `<strong>${html}</strong>`;
        if (c.italic) html = `<em>${html}</em>`;
        if (c.underline) html = `<u>${html}</u>`;
        if (c.strikethrough) html = `<s>${html}</s>`;
        return html;
      }
      if (c.type === "link") {
        return `<a href="${escapeHtml(safeUrl(c.url))}">${renderChildren(c.children)}</a>`;
      }
      if (c.type === "list-item") return `<li>${renderChildren(c.children)}</li>`;
      return "";
    })
    .join("");
}

/** Renders Strapi "blocks" rich text to safe HTML (all text is escaped). */
export function blocksToHtml(blocks: Block[] | null | undefined): string {
  return (blocks ?? [])
    .map((b) => {
      const inner = renderChildren(b.children);
      switch (b.type) {
        case "paragraph":
          return `<p>${inner}</p>`;
        case "heading": {
          const level = Math.min(Math.max(Number((b as { level?: number }).level) || 2, 2), 6);
          return `<h${level}>${inner}</h${level}>`;
        }
        case "list":
          return (b as { format?: string }).format === "ordered" ? `<ol>${inner}</ol>` : `<ul>${inner}</ul>`;
        case "quote":
          return `<blockquote>${inner}</blockquote>`;
        default:
          return inner ? `<p>${inner}</p>` : "";
      }
    })
    .join("\n");
}
