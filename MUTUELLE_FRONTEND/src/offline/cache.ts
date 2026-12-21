/**
 * Cache des lectures (GET) : la dernière réponse de chaque route est gardée sur l'appareil,
 * par utilisateur, pour afficher les écrans sans réseau.
 */
import AsyncStorage from "@react-native-async-storage/async-storage";

const PREFIX = "mutuelle.cache:";
let scope = "anonyme";

export interface CacheEntry<T = unknown> { at: string; data: T }

/** Utilisateur courant : chaque compte a son propre cache. */
export const setCacheScope = (s: string | null | undefined) => { scope = s || "anonyme"; };

const key = (k: string) => `${PREFIX}${scope}:${k}`;

export async function lireCache<T>(k: string): Promise<CacheEntry<T> | null> {
  try {
    const raw = await AsyncStorage.getItem(key(k));
    return raw ? (JSON.parse(raw) as CacheEntry<T>) : null;
  } catch {
    return null;
  }
}

export async function ecrireCache(k: string, data: unknown): Promise<void> {
  try {
    await AsyncStorage.setItem(key(k), JSON.stringify({ at: new Date().toISOString(), data }));
  } catch {
    // Stockage plein ou indisponible : l'application continue sans cache.
  }
}

/** À la déconnexion : supprime les données en cache du compte. */
export async function viderCache(s: string | null | undefined): Promise<void> {
  try {
    const p = `${PREFIX}${s || "anonyme"}:`;
    const keys = (await AsyncStorage.getAllKeys()).filter((k) => k.startsWith(p));
    if (keys.length) await AsyncStorage.multiRemove(keys);
  } catch {
    // ignoré
  }
}
