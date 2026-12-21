import { activePalette } from "./themeStore";

/**
 * Design system — repris de responsive-frontend-main (src/styles.css, thème « Mutuelle :
 * a calm, community-first financial workspace »). Couleurs oklch converties en hexadécimal.
 * Aucune couleur ne doit être écrite en dur hors de ce fichier.
 */
export const COLORS: Record<
  | "background" | "foreground" | "card" | "primary" | "primaryForeground" | "secondary" | "muted" | "mutedForeground"
  | "accent" | "border" | "sidebar" | "mint" | "blue" | "blueInk" | "peach" | "peachInk" | "lavender" | "lavenderInk"
  | "warning" | "warningBg" | "inactive" | "inactiveBg" | "banner" | "bannerInk" | "destructive" | "destructiveBg"
  | "overlay" | "shadow" | "logoBg" | "logoInk", string> = {
  background: "#F5F8F6",
  foreground: "#192922",
  card: "#FFFFFF",
  primary: "#1E6048",
  primaryForeground: "#FFFFFF",
  secondary: "#E9F5ED",
  muted: "#F0F4F1",
  mutedForeground: "#68756F",
  accent: "#D6F0DE",
  border: "#E2E7E3",
  sidebar: "#FDFFFD",
  mint: "#DAF5E2",
  blue: "#E1F2FC",
  blueInk: "#3371A2",
  peach: "#FFEFDD",
  peachInk: "#BF6E3E",
  lavender: "#EEECFF",
  lavenderInk: "#7167A5",
  warning: "#D49838",
  warningBg: "#FFF3DB",
  inactive: "#CD7769",
  inactiveBg: "#FFEBE9",
  banner: "#D8F2E0",
  bannerInk: "#0E3929",
  destructive: "#C2362D",
  destructiveBg: "#FDECEA",
  overlay: "rgba(12, 20, 15, 0.4)",
  shadow: "#0C140F",
  logoBg: "#B6E9CD",
  logoInk: "#174A3B",
};

// Thème choisi dans Paramètres › Apparence (réunion §3.15) : remplace les couleurs de marque
// avant que les écrans ne construisent leurs styles. Par défaut : orange.
Object.assign(COLORS, activePalette());

/** Tons des pastilles (icônes, avatars) : fond + encre, comme les classes .mint/.blue/.peach/.lavender. */
export type Tone = "mint" | "blue" | "peach" | "lavender";
export const TONES: Record<Tone, { bg: string; ink: string }> = {
  mint: { bg: COLORS.mint, ink: COLORS.primary },
  blue: { bg: COLORS.blue, ink: COLORS.blueInk },
  peach: { bg: COLORS.peach, ink: COLORS.peachInk },
  lavender: { bg: COLORS.lavender, ink: COLORS.lavenderInk },
};

export const withAlpha = (hex: string, alpha: string): string => `${hex}${alpha}`;

export const FONTS = {
  regular: "Inter",
  medium: "Inter-Medium",
  semibold: "Inter-SemiBold",
  bold: "Inter-Bold",
} as const;

export const SPACING = { xs: 4, sm: 8, md: 12, lg: 16, xl: 24, xxl: 32 } as const;
export const RADIUS = { sm: 5, md: 7, lg: 9, xl: 12, xxl: 14, full: 9999 } as const;

export const TYPOGRAPHY = {
  h1: { fontFamily: FONTS.bold, fontSize: 26, lineHeight: 32, letterSpacing: -0.8 },
  h2: { fontFamily: FONTS.semibold, fontSize: 16, lineHeight: 22, letterSpacing: -0.3 },
  h3: { fontFamily: FONTS.semibold, fontSize: 14, lineHeight: 20 },
  body: { fontFamily: FONTS.regular, fontSize: 14, lineHeight: 21 },
  bodyMedium: { fontFamily: FONTS.medium, fontSize: 14, lineHeight: 21 },
  small: { fontFamily: FONTS.regular, fontSize: 12, lineHeight: 18 },
  smallMedium: { fontFamily: FONTS.medium, fontSize: 12, lineHeight: 18 },
  tiny: { fontFamily: FONTS.regular, fontSize: 11, lineHeight: 15 },
  eyebrow: { fontFamily: FONTS.semibold, fontSize: 10, lineHeight: 14, letterSpacing: 1.5, textTransform: "uppercase" as const },
  stat: { fontFamily: FONTS.semibold, fontSize: 25, lineHeight: 31, letterSpacing: -0.9, fontVariant: ["tabular-nums"] as ("tabular-nums")[] },
} as const;

export const SHADOW = {
  shadowColor: COLORS.shadow,
  shadowOffset: { width: 0, height: 2 },
  shadowOpacity: 0.04,
  shadowRadius: 7,
  elevation: 1,
} as const;

/** Points de rupture du CSS d'origine. */
export const BREAKPOINTS = { phone: 700, tablet: 960, laptop: 1180, wide: 1500 } as const;
export const SIDEBAR_WIDTH = 236;
export const TOUCH_MIN = 44;
