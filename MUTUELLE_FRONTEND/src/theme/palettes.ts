/**
 * Palettes de l'application (réunion §3.15 : couleurs personnalisables depuis les paramètres).
 * Ce fichier n'importe rien : il est lu avant le chargement des écrans (voir index.ts).
 * Seules les couleurs « de marque » changent ; les couleurs d'état (alerte, erreur…) restent fixes.
 */
export interface Palette {
  primary: string;
  secondary: string;
  accent: string;
  mint: string;
  banner: string;
  bannerInk: string;
  background: string;
  foreground: string;
  sidebar: string;
  muted: string;
  mutedForeground: string;
  border: string;
  logoBg: string;
  logoInk: string;
}

export type ThemeId = "orange" | "orange-vif" | "orange-clair" | "bleu-vert" | "vert" | "personnalise";

/** Orange par défaut : le plus clair qui garde un texte blanc lisible (contraste AA ≥ 4,5). */
const ORANGE: Palette = {
  primary: "#B85A1C",
  secondary: "#FCEFE6",
  accent: "#FBE3D2",
  mint: "#FDE8DA",
  banner: "#FBE0CC",
  bannerInk: "#5A2A0B",
  background: "#FBF7F4",
  foreground: "#2A1D15",
  sidebar: "#FFFDFB",
  muted: "#F6EFEA",
  mutedForeground: "#7A6B62",
  border: "#EDE3DC",
  logoBg: "#F6C9A8",
  logoInk: "#7A3A10",
};

export const PALETTES: Record<Exclude<ThemeId, "personnalise">, { label: string; description: string; palette: Palette }> = {
  orange: { label: "Orange", description: "Thème par défaut", palette: ORANGE },
  "orange-vif": {
    label: "Orange vif",
    description: "#E73E01 ; texte blanc un peu moins contrasté",
    palette: { ...ORANGE, primary: "#E73E01", logoInk: "#8A2600" },
  },
  "orange-clair": {
    label: "Orange clair",
    description: "Plus lumineux ; texte blanc moins contrasté",
    palette: { ...ORANGE, primary: "#E07B39" },
  },
  "bleu-vert": {
    label: "Bleu et vert",
    description: "Proposé par l'enseignante",
    palette: {
      primary: "#1F5FA8",
      secondary: "#E7F1FA",
      accent: "#D9EBF8",
      mint: "#DDF3E4",
      banner: "#DDEFF9",
      bannerInk: "#0F3557",
      background: "#F4F8FB",
      foreground: "#16263A",
      sidebar: "#FCFEFF",
      muted: "#EEF3F7",
      mutedForeground: "#63727F",
      border: "#E0E7EE",
      logoBg: "#BFE6CF",
      logoInk: "#1F5FA8",
    },
  },
  vert: {
    label: "Vert",
    description: "Ancien thème",
    palette: {
      primary: "#1E6048",
      secondary: "#E9F5ED",
      accent: "#D6F0DE",
      mint: "#DAF5E2",
      banner: "#D8F2E0",
      bannerInk: "#0E3929",
      background: "#F5F8F6",
      foreground: "#192922",
      sidebar: "#FDFFFD",
      muted: "#F0F4F1",
      mutedForeground: "#68756F",
      border: "#E2E7E3",
      logoBg: "#B6E9CD",
      logoInk: "#174A3B",
    },
  },
};

export const DEFAULT_THEME: ThemeId = "orange";

export interface ThemeChoice {
  id: ThemeId;
  /** Couleur principale choisie pour le thème personnalisé (#RRGGBB). */
  custom?: string;
}

const HEX = /^#[0-9A-Fa-f]{6}$/;
export const isHex = (v: string): boolean => HEX.test(v);

const channels = (hex: string): number[] => [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16));
const toHex = (c: number[]): string => `#${c.map((x) => Math.round(Math.max(0, Math.min(255, x))).toString(16).padStart(2, "0")).join("").toUpperCase()}`;
/** Mélange une couleur avec du blanc (t > 0) ou du noir (t < 0). */
export const mix = (hex: string, t: number): string =>
  toHex(channels(hex).map((x) => (t >= 0 ? x + (255 - x) * t : x * (1 + t))));

/** Contraste WCAG entre deux couleurs. */
export function contrast(a: string, b: string): number {
  const lum = (hex: string) => {
    const [r, g, bl] = channels(hex).map((x) => {
      const c = x / 255;
      return c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4;
    });
    return 0.2126 * r + 0.7152 * g + 0.0722 * bl;
  };
  const [x, y] = [lum(a), lum(b)].sort((m, n) => n - m);
  return (x + 0.05) / (y + 0.05);
}

/** Palette dérivée d'une seule couleur principale (thème personnalisé). */
export function paletteFrom(primary: string): Palette {
  return {
    ...ORANGE,
    primary,
    secondary: mix(primary, 0.9),
    accent: mix(primary, 0.84),
    mint: mix(primary, 0.87),
    banner: mix(primary, 0.8),
    bannerInk: mix(primary, -0.55),
    background: mix(primary, 0.97),
    sidebar: mix(primary, 0.99),
    muted: mix(primary, 0.94),
    border: mix(primary, 0.88),
    logoBg: mix(primary, 0.65),
    logoInk: mix(primary, -0.4),
    foreground: "#1F1F1F",
    mutedForeground: "#6B6B6B",
  };
}

export function paletteFor(choice: ThemeChoice): Palette {
  if (choice.id === "personnalise") return choice.custom && isHex(choice.custom) ? paletteFrom(choice.custom.toUpperCase()) : ORANGE;
  return (PALETTES[choice.id] ?? PALETTES.orange).palette;
}
