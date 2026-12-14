import { describe, expect, it } from "vitest";
import { apkUrl, appLink, blocksToHtml, cmsMediaUrl, formatGpsPrice, formatMoney, isExternal, planUrl, safeUrl, signInUrl } from "../src/lib/format";

describe("prices", () => {
  it("formats plan prices", () => {
    expect(formatMoney(8)).toBe("$8");
    expect(formatMoney("12.5", "USD")).toBe("$12.50");
    expect(formatMoney(18, "EUR")).toBe("€18");
  });

  it("formats GPS option prices like Figma", () => {
    expect(formatGpsPrice({ price: 0, billing: "free" })).toBe("$0");
    expect(formatGpsPrice({ price: 79, billing: "once" })).toBe("$79 once");
    expect(formatGpsPrice({ price: "6", billing: "monthly" })).toBe("$6 / month");
  });
});

describe("Sign in and Download links", () => {
  it("uses the CMS value first", () => {
    expect(signInUrl({ signInUrl: "/app/" }, {})).toBe("/app/");
    expect(apkUrl({ androidDownloadUrl: "https://x/app.apk" }, {})).toBe("https://x/app.apk");
  });

  it("falls back to defaults", () => {
    expect(signInUrl(null, {})).toBe("/app/");
    expect(signInUrl({ signInUrl: "" }, {})).toBe("/app/");
    expect(apkUrl(null, {})).toContain("github.com/sampedro2002/fleetpulse/releases");
  });

  it("detects external links", () => {
    expect(isExternal("https://github.com")).toBe(true);
    expect(isExternal("/app/")).toBe(false);
    expect(isExternal("#plans")).toBe(false);
  });
});

describe("blocksToHtml", () => {
  it("renders Strapi blocks", () => {
    const html = blocksToHtml([
      { type: "heading", level: 1, children: [{ type: "text", text: "Data" }] },
      {
        type: "paragraph",
        children: [
          { type: "text", text: "We keep ", bold: false },
          { type: "text", text: "only", bold: true },
          { type: "link", url: "mailto:hello@fleetpulse.app", children: [{ type: "text", text: " mail" }] },
        ],
      },
      { type: "list", format: "unordered", children: [{ type: "list-item", children: [{ type: "text", text: "a" }] }] },
    ]);
    expect(html).toContain("<h2>Data</h2>"); // h1 is reserved for the page title
    expect(html).toContain("<strong>only</strong>");
    expect(html).toContain('<a href="mailto:hello@fleetpulse.app"> mail</a>');
    expect(html).toContain("<ul><li>a</li></ul>");
  });

  it("escapes HTML and blocks javascript: links", () => {
    const html = blocksToHtml([
      {
        type: "paragraph",
        children: [
          { type: "text", text: "<script>alert(1)</script>" },
          { type: "link", url: "javascript:alert(1)", children: [{ type: "text", text: "x" }] },
        ],
      },
    ]);
    expect(html).not.toContain("<script>");
    expect(html).toContain("&lt;script&gt;");
    expect(html).toContain('href="#"');
    expect(safeUrl(" https://ok")).toBe(" https://ok");
  });

  it("returns an empty string for no content", () => {
    expect(blocksToHtml(null)).toBe("");
  });
});

describe("appLink and planUrl", () => {
  it("keeps /app paths when APP_URL is not set (QA and PROD: Caddy serves /app/)", () => {
    expect(appLink("/app/", {})).toBe("/app/");
    expect(signInUrl({ signInUrl: "/app/" }, {})).toBe("/app/");
    expect(planUrl("fleet", { signInUrl: "/app/" }, {})).toBe("/app/?plan=fleet");
  });

  it("sends /app paths to APP_URL in local development", () => {
    const env = { APP_URL: "http://localhost:5173/app/" };
    expect(appLink("/app/", env)).toBe("http://localhost:5173/app/");
    expect(signInUrl({ signInUrl: "/app/" }, env)).toBe("http://localhost:5173/app/");
    expect(planUrl("fleet", null, env)).toBe("http://localhost:5173/app/?plan=fleet");
  });

  it("does not touch other links", () => {
    const env = { APP_URL: "http://localhost:5173/app/" };
    expect(appLink("#plans", env)).toBe("#plans");
    expect(appLink("/legal/terms-of-use", env)).toBe("/legal/terms-of-use");
    expect(appLink("/apple", env)).toBe("/apple");
    expect(appLink("https://github.com/x", env)).toBe("https://github.com/x");
  });

  it("blocks unsafe schemes such as javascript:", () => {
    expect(appLink("javascript:alert(1)", {})).toBe("#");
    expect(appLink(" data:text/html,hi", {})).toBe("#");
    expect(apkUrl({ androidDownloadUrl: "javascript:alert(1)" }, {})).toBe("#");
  });
});

describe("cmsMediaUrl", () => {
  it("prefixes relative CMS media paths with CMS_URL", () => {
    expect(cmsMediaUrl("/uploads/hero.png", { CMS_URL: "http://cms:1337/" })).toBe("http://cms:1337/uploads/hero.png");
    expect(cmsMediaUrl("/uploads/hero.png", {})).toBe("http://localhost:1337/uploads/hero.png");
  });

  it("keeps absolute URLs and blocks unsafe schemes", () => {
    expect(cmsMediaUrl("https://cdn.example.com/hero.png", { CMS_URL: "http://cms:1337" })).toBe("https://cdn.example.com/hero.png");
    expect(cmsMediaUrl("javascript:alert(1)", { CMS_URL: "http://cms:1337" })).toBe("#");
  });
});
