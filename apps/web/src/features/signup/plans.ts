// Prices of Jira FTW-185 (2026-12-17), the same as Plan.java in core-api. USD, without IVA.
export const PLANS = {
  personal: { code: "PERSONAL", name: "Personal", phone: 4, gps: 8, max: 3 },
  fleet: { code: "FLEET", name: "Fleet", phone: 8, gps: 12, max: 25 },
  business: { code: "BUSINESS", name: "Business", phone: 11, gps: 15, max: 100 },
} as const;
export type PlanSlug = keyof typeof PLANS;
export const GPS_INSTALL = 89;

/** The GPS is paid once per vehicle; every vehicle pays its monthly price. */
export function totals(plan: PlanSlug, gps: number, phone: number) {
  const monthly = gps * PLANS[plan].gps + phone * PLANS[plan].phone;
  return { firstMonth: monthly + gps * GPS_INSTALL, monthly };
}

export const money = (value: number) => `$${value}`;

export const SIGN_IN_URL = import.meta.env.BASE_URL;
export const PLANS_URL = "/#plans";

/** Plan slug of an API plan code, for example FLEET -> fleet. */
export function planSlugFor(code: string): PlanSlug {
  return (Object.keys(PLANS) as PlanSlug[]).find((slug) => PLANS[slug].code === code) ?? "personal";
}
