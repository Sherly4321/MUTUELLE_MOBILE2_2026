/**
 * Thème choisi sur l'appareil (réunion §3.15). Lu une fois au démarrage, avant le chargement
 * des écrans (index.ts) : les styles sont alors construits avec les bonnes couleurs.
 * Ce module n'importe pas tokens.ts.
 */
import { Platform } from "react-native";
import AsyncStorage from "@react-native-async-storage/async-storage";
import { DEFAULT_THEME, Palette, ThemeChoice, paletteFor } from "./palettes";

const KEY = "mutuelle.theme";
let current: ThemeChoice = { id: DEFAULT_THEME };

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
}

export const currentTheme = (): ThemeChoice => current;
export const activePalette = (): Palette => paletteFor(current);

/**
 * Enregistre le thème puis recharge l'application pour l'appliquer.
 * Renvoie false quand le rechargement immédiat est impossible (application mobile) :
 * le thème s'applique alors au prochain démarrage.
 */
export async function saveTheme(choice: ThemeChoice): Promise<boolean> {
  await AsyncStorage.setItem(KEY, JSON.stringify(choice));
  current = choice;
  const loc = (globalThis as { location?: { reload?: () => void } }).location;
  if (Platform.OS === "web" && loc?.reload) {
    loc.reload();
    return true;
  }
  return false;
}
