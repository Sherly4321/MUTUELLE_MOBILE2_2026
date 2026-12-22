/**
 * Thème de la mutuelle (lot 10) : choisi par la secrétaire générale, le même pour tous.
 * Lu au démarrage, avant le chargement des écrans (index.ts), depuis le serveur ;
 * hors ligne, la dernière copie gardée sur l'appareil est utilisée.
 * Ce module n'importe pas tokens.ts.
 */
import { Platform } from "react-native";
import AsyncStorage from "@react-native-async-storage/async-storage";
import { DEFAULT_THEME, Palette, ThemeChoice, ThemeId, paletteFor } from "./palettes";

const KEY = "mutuelle.theme";
const BASE = (process.env.EXPO_PUBLIC_API_BASE_URL?.trim() || "http://localhost:8080").replace(/\/+$/, "");
let current: ThemeChoice = { id: DEFAULT_THEME };

interface ApparenceServeur { palette?: string; primaire?: string | null }

const versChoix = (a: ApparenceServeur): ThemeChoice => ({
  id: (a.palette as ThemeId) || DEFAULT_THEME,
  custom: a.palette === "personnalise" && a.primaire ? a.primaire : undefined,
});

async function lireServeur(ms: number): Promise<ThemeChoice | null> {
  const ctrl = typeof AbortController !== "undefined" ? new AbortController() : null;
  const t = setTimeout(() => ctrl?.abort(), ms);
  try {
    const r = await fetch(`${BASE}/api/apparence`, { signal: ctrl?.signal });
    if (!r.ok) return null;
    return versChoix(await r.json());
  } catch {
    return null;
  } finally {
    clearTimeout(t);
  }
}

/** À appeler avant de charger App (index.ts). Ne lève jamais d'erreur. */
export async function preloadTheme(): Promise<void> {
  try {
    const raw = await AsyncStorage.getItem(KEY);
    if (raw) {
      const parsed = JSON.parse(raw) as Partial<ThemeChoice>;
      current = { id: parsed.id ?? DEFAULT_THEME, custom: parsed.custom };
    }
  } catch {
    current = { id: DEFAULT_THEME };
  }
  const serveur = await lireServeur(3000);
  if (serveur) {
    current = serveur;
    AsyncStorage.setItem(KEY, JSON.stringify(serveur)).catch(() => {});
  }
}

export const currentTheme = (): ThemeChoice => current;
export const activePalette = (): Palette => paletteFor(current);

/**
 * Enregistre le thème de la mutuelle (secrétaire générale), puis recharge l'application.
 * Renvoie false quand le rechargement immédiat est impossible (application mobile).
 * Lève une erreur avec le message du serveur en cas de refus.
 */
export async function saveTheme(choice: ThemeChoice, posteId: string): Promise<boolean> {
  const r = await fetch(`${BASE}/api/apparence`, {
    method: "PUT",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ posteId, palette: choice.id, primaire: choice.id === "personnalise" ? choice.custom : null }),
  });
  if (!r.ok) {
    const body = await r.json().catch(() => ({} as { message?: string }));
    throw new Error(body.message || "Le serveur a refusé le changement de thème.");
  }
  await AsyncStorage.setItem(KEY, JSON.stringify(choice));
  current = choice;
  const loc = (globalThis as { location?: { reload?: () => void } }).location;
  if (Platform.OS === "web" && loc?.reload) {
    loc.reload();
    return true;
  }
  return false;
}
