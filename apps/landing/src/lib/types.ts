// Shapes of the Strapi 5 content types read by the landing (see docs/specs/FTW-58.md).
// Strapi 5 returns flat objects inside `data` (no `attributes` wrapper).

export type Link = { label: string; url: string };
export type TextItem = { text: string };
export type SectionHeader = { eyebrow?: string | null; title?: string | null; subtitle?: string | null };
export type LinkGroup = { title: string; links: Link[] };
export type FormField = { label: string; placeholder?: string | null };
export type Media = { url: string; alternativeText?: string | null } | null;

/** Strapi "blocks" rich text (used by legal pages and blog posts). */
export type BlockChild =
  | { type: "text"; text: string; bold?: boolean; italic?: boolean; underline?: boolean; code?: boolean; strikethrough?: boolean }
  | { type: "link"; url: string; children: BlockChild[] }
  | { type: "list-item"; children: BlockChild[] };
export type Block =
  | { type: "paragraph"; children: BlockChild[] }
  | { type: "heading"; level: number; children: BlockChild[] }
  | { type: "list"; format: "ordered" | "unordered"; children: BlockChild[] }
  | { type: "quote"; children: BlockChild[] }
  | { type: string; children?: BlockChild[] };

export type SiteSetting = {
  siteName: string;
  menuLinks: Link[];
  signInLabel: string;
  signInUrl?: string | null;
  ctaLabel: string;
  ctaUrl: string;
  androidDownloadUrl?: string | null;
  contactEyebrow?: string | null;
  contactTitle?: string | null;
  contactText?: string | null;
  contactEmail?: string | null;
  contactLocation?: string | null;
  formName?: FormField | null;
  formCompany?: FormField | null;
  formEmail?: FormField | null;
  formVehicles?: FormField | null;
  formMessage?: FormField | null;
  formSubmitLabel?: string | null;
  footerText?: string | null;
  footerColumns: LinkGroup[];
  copyright?: string | null;
  footerNote?: string | null;
};

export type Hero = {
  badge?: string | null;
  title: string;
  subtitle?: string | null;
  primaryCta?: Link | null;
  secondaryCta?: Link | null;
  image?: Media;
  trustItems: TextItem[];
};

export type LandingPage = {
  seo?: { metaTitle?: string | null; metaDescription?: string | null; shareImage?: Media } | null;
  problemsHeader?: SectionHeader | null;
  featuresHeader?: SectionHeader | null;
  audiencesHeader?: SectionHeader | null;
  platformsHeader?: SectionHeader | null;
  pricingHeader?: SectionHeader | null;
  gpsOptionsTitle?: string | null;
  finalCtaTitle?: string | null;
  finalCtaText?: string | null;
  finalCtaPrimary?: Link | null;
  finalCtaSecondary?: Link | null;
};

type Ordered = { order?: number | null };

export type ProblemSolution = Ordered & {
  problem: string;
  problemText?: string | null;
  solution: string;
  solutionText?: string | null;
  icon?: string | null;
};
export type Feature = Ordered & { title: string; description?: string | null; icon?: string | null };
export type Audience = Ordered & { role: string; title: string; description?: string | null; icon?: string | null };
export type Platform = Ordered & {
  name: string;
  description?: string | null;
  icon?: string | null;
  linkLabel?: string | null;
  linkUrl?: string | null;
};
export type Plan = Ordered & {
  name: string;
  slug: string;
  pricePerVehicle: number | string;
  currency?: string | null;
  features: TextItem[];
  highlighted?: boolean | null;
  badge?: string | null;
  ctaLabel?: string | null;
};
export type GpsOption = Ordered & {
  name: string;
  price: number | string;
  billing: "free" | "once" | "monthly";
  description?: string | null;
  personalOnly?: boolean | null;
};
export type Faq = Ordered & { question: string; answer: string };
export type LegalPage = { title: string; slug: string; content: Block[] };

/** Everything the home page needs. A part is null/[] when the CMS did not answer for it. */
export type LandingContent = {
  site: SiteSetting | null;
  hero: Hero | null;
  page: LandingPage | null;
  problems: ProblemSolution[];
  features: Feature[];
  audiences: Audience[];
  platforms: Platform[];
  plans: Plan[];
  gpsOptions: GpsOption[];
  faqs: Faq[];
  /** Names of the CMS calls that failed (empty = everything loaded). */
  errors: string[];
};
