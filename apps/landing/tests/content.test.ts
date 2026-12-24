import { describe, expect, it, vi } from "vitest";
import { createCmsClient } from "../src/lib/cms";
import { byOrder, loadLandingContent, loadLegalPage } from "../src/lib/content";
import { strapiMock } from "./cmsMock";

const client = (failing: string[] = []) => {
  const mock = strapiMock({ failing });
  return { cms: createCmsClient({ baseUrl: "http://cms:1337", cacheSeconds: 60 }, mock.fetchImpl), calls: mock.calls };
};

describe("loadLandingContent", () => {
  it("loads every block of the landing from the CMS, sorted by order", async () => {
    const { cms, calls } = client();
    const c = await loadLandingContent(cms);

    expect(c.errors).toEqual([]);
    expect(c.hero?.title).toBe("See every truck, every second.");
    expect(c.site?.footerColumns.map((g) => g.title)).toEqual(["Product", "Company", "Legal"]);
    expect(c.page?.pricingHeader?.title).toBe("One price per vehicle, every month");
    expect(c.plans.map((p) => p.slug)).toEqual(["personal", "fleet", "business"]);
    expect(c.problems).toHaveLength(3);
    expect(c.features).toHaveLength(5);
    expect(c.audiences.map((a) => a.role)).toEqual(["company", "personal-owner", "customer"]);
    expect(c.platforms).toHaveLength(3);
    expect(c.gpsOptions.map((o) => o.billing)).toEqual(["free", "once"]);
    expect(c.faqs).toHaveLength(4);
    expect(c.page?.demoCards?.map((card) => card.icon)).toEqual(["map", "bell", "history", "qr"]);
    expect(c.page?.serviceCards?.map((card) => card.badge)).toEqual(["GPS", "SIM", "1 yr"]);
    expect(calls).toHaveLength(10);
    expect(calls.some((u) => u.includes("populate[footerColumns][populate][links]=true"))).toBe(true);
  });

  it("keeps the page working when part of the CMS fails", async () => {
    const error = vi.spyOn(console, "error").mockImplementation(() => {});
    const { cms } = client(["plans", "hero"]);
    const c = await loadLandingContent(cms);

    expect(c.errors.sort()).toEqual(["hero", "plans"]);
    expect(c.hero).toBeNull();
    expect(c.plans).toEqual([]);
    expect(c.features).toHaveLength(5);
    error.mockRestore();
  });
});

describe("loadLegalPage", () => {
  it("finds a legal page by slug, or null without calling CMS for unknown slugs", async () => {
    const { cms, calls } = client();
    expect(await loadLegalPage(cms, "nope")).toBeNull();
    expect(calls).toHaveLength(0);
    expect((await loadLegalPage(cms, "privacy-policy"))?.title).toBe("Privacy policy");
  });
});

describe("byOrder", () => {
  it("sorts by order and puts items without order last", () => {
    expect(byOrder([{ order: 2 }, { order: null }, { order: 1 }]).map((i) => i.order)).toEqual([1, 2, null]);
    expect(byOrder(undefined)).toEqual([]);
  });
});
