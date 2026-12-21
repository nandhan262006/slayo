import type { CSSProperties } from "react";

export type TemplateId =
  | "studio"
  | "artprint"
  | "technical"
  | "noir"
  | "aether";

export const TEMPLATE_IDS = [
  "studio",
  "artprint",
  "technical",
  "noir",
  "aether",
] as const;

export type Template = {
  id: TemplateId;
  name: string;
  blurb: string;
  swatch: [string, string];
  hero: "left" | "center";
  aspect: string;
  gap: string;
  radius: string;
  gridClass: string;
  featuredFirst: boolean;
  vars: {
    bg: string;
    surface: string;
    ink: string;
    soft: string;
    hairline: string;
    accent: string;
    serif: string;
    sans: string;
    lboxBg: string;
    lboxInk: string;
    lboxSoft: string;
    lboxHairline: string;
  };
};

const FRAUNCES = "var(--font-fraunces), Georgia, 'Times New Roman', serif";
const CORMORANT = "var(--font-cormorant), Georgia, 'Times New Roman', serif";
const INTER = "var(--font-inter), ui-sans-serif, system-ui, sans-serif";
const SPACE = "var(--font-space), ui-sans-serif, system-ui, sans-serif";

export const TEMPLATES: Template[] = [
  {
    id: "studio",
    name: "Studio",
    blurb: "Warm paper, quiet editorial",
    swatch: ["#f6f4ef", "#b5451f"],
    hero: "left",
    aspect: "4 / 5",
    gap: "12px",
    radius: "0",
    gridClass: "md:grid-cols-3 lg:grid-cols-4",
    featuredFirst: false,
    vars: {
      bg: "#f6f4ef",
      surface: "#efece5",
      ink: "#1a1712",
      soft: "#6b655a",
      hairline: "#e2ddd2",
      accent: "#b5451f",
      serif: FRAUNCES,
      sans: INTER,
      lboxBg: "#14120f",
      lboxInk: "#f3f0ea",
      lboxSoft: "#98917f",
      lboxHairline: "#3a362f",
    },
  },
  {
    id: "artprint",
    name: "Artprint",
    blurb: "Ivory paper, centered magazine",
    swatch: ["#fbf8f3", "#8a5a2b"],
    hero: "center",
    aspect: "3 / 4",
    gap: "24px",
    radius: "0",
    gridClass: "md:grid-cols-2 lg:grid-cols-3",
    featuredFirst: false,
    vars: {
      bg: "#fbf8f3",
      surface: "#f2ecdf",
      ink: "#33291f",
      soft: "#8a7b68",
      hairline: "#e8dfd0",
      accent: "#8a5a2b",
      serif: CORMORANT,
      sans: INTER,
      lboxBg: "#f5efe4",
      lboxInk: "#33291f",
      lboxSoft: "#8a7b68",
      lboxHairline: "#d8cbb4",
    },
  },
  {
    id: "technical",
    name: "Technical",
    blurb: "Swiss grid, black & white",
    swatch: ["#ffffff", "#0d0d0d"],
    hero: "center",
    aspect: "1 / 1",
    gap: "8px",
    radius: "0",
    gridClass: "md:grid-cols-4 lg:grid-cols-5",
    featuredFirst: false,
    vars: {
      bg: "#ffffff",
      surface: "#f2f2f0",
      ink: "#0d0d0d",
      soft: "#8f8f8b",
      hairline: "#e0e0dd",
      accent: "#0d0d0d",
      serif: FRAUNCES,
      sans: SPACE,
      lboxBg: "#ffffff",
      lboxInk: "#0d0d0d",
      lboxSoft: "#8f8f8b",
      lboxHairline: "#d8d8d4",
    },
  },
  {
    id: "noir",
    name: "Noir",
    blurb: "Charcoal stage, spotlight gold",
    swatch: ["#131210", "#c9a227"],
    hero: "center",
    aspect: "4 / 5",
    gap: "16px",
    radius: "0",
    gridClass: "md:grid-cols-3 lg:grid-cols-4",
    featuredFirst: false,
    vars: {
      bg: "#131210",
      surface: "#1f1c19",
      ink: "#efece6",
      soft: "#8f8a80",
      hairline: "#2c2923",
      accent: "#c9a227",
      serif: FRAUNCES,
      sans: INTER,
      lboxBg: "#0c0b0a",
      lboxInk: "#efece6",
      lboxSoft: "#8f8a80",
      lboxHairline: "#2c2923",
    },
  },
  {
    id: "aether",
    name: "Aether",
    blurb: "White space, one feature image",
    swatch: ["#fafafa", "#161616"],
    hero: "left",
    aspect: "4 / 5",
    gap: "32px",
    radius: "2px",
    gridClass: "md:grid-cols-2 lg:grid-cols-3",
    featuredFirst: true,
    vars: {
      bg: "#fafafa",
      surface: "#f1f1ef",
      ink: "#161616",
      soft: "#7a7a76",
      hairline: "#e6e6e2",
      accent: "#161616",
      serif: CORMORANT,
      sans: INTER,
      lboxBg: "#f5f5f3",
      lboxInk: "#161616",
      lboxSoft: "#7a7a76",
      lboxHairline: "#d9d9d5",
    },
  },
];

export const TEMPLATE_MAP = Object.fromEntries(
  TEMPLATES.map((t) => [t.id, t])
) as Record<TemplateId, Template>;

export function getTemplate(id: string | undefined): Template {
  return (id && TEMPLATE_MAP[id as TemplateId]) || TEMPLATES[0];
}

export function isTemplateId(v: unknown): v is TemplateId {
  return typeof v === "string" && v in TEMPLATE_MAP;
}

/** Maps template color tokens onto CSS custom properties for a wrapper. */
export function templateStyle(vars: Template["vars"]): CSSProperties {
  return {
    "--bg": vars.bg,
    "--surface": vars.surface,
    "--ink": vars.ink,
    "--soft": vars.soft,
    "--hairline": vars.hairline,
    "--accent": vars.accent,
    "--serif": vars.serif,
    "--sans": vars.sans,
    "--lbox-bg": vars.lboxBg,
    "--lbox-ink": vars.lboxInk,
    "--lbox-soft": vars.lboxSoft,
    "--lbox-hairline": vars.lboxHairline,
  } as CSSProperties;
}
