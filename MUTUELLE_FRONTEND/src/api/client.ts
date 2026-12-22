import axios, { AxiosError } from "axios";
import { ROUTES, RouteKey, buildPath, isServed } from "./contract";
import { isOnline, markOffline, markOnline, noteCache, onReconnect, subscribe as onNetworkChange } from "../offline/network";
import { ecrireCache, lireCache } from "../offline/cache";
import { OperationEnAttente, configurerFile, mettreEnFile, nouvelleCle, peutAttendre } from "../offline/outbox";

/**
 * Client HTTP unique du frontend A.
 *
 * - URL de base : EXPO_PUBLIC_API_BASE_URL (contrat §3), jamais d'URL écrite dans un écran.
 *   Vide (développement local) → http://localhost:8080 ; en ligne (Vercel) → URL du backend Render,
 *   intégrée au moment de la construction du site.
 * - Preuve d'identité : en-tête Authorization: Bearer <jeton> (contrat §4), fourni par la
 *   session (src/session). Tant que le backend ne délivre pas de jeton, aucun en-tête n'est envoyé.
 * - Seules les routes du contrat sont appelables, via `callRoute`.
 */

/** Adresse utilisée quand la variable est vide (développement local). */
export const DEFAULT_API_BASE_URL = "http://localhost:8080";

export const API_BASE_URL = (process.env.EXPO_PUBLIC_API_BASE_URL?.trim() || DEFAULT_API_BASE_URL).replace(/\/+$/, "");

const http = axios.create({
  baseURL: API_BASE_URL,
  // 60 s : sur l'offre gratuite de Render, le backend se met en veille et met jusqu'à une minute à se réveiller.
  timeout: 60000,
  headers: { "Content-Type": "application/json", Accept: "application/json" },
});

let tokenProvider: () => string | null | undefined = () => null;
let onUnauthorized: () => void = () => {};

/** Branché par la session : fournit le jeton courant et la réaction à un 401. */
export function configureAuth(options: { getToken: () => string | null | undefined; onUnauthorized: () => void }) {
  tokenProvider = options.getToken;
  onUnauthorized = options.onUnauthorized;
}

http.interceptors.request.use((config) => {
  const token = tokenProvider();
  if (token) {
    config.headers = config.headers ?? {};
    (config.headers as Record<string, string>).Authorization = `Bearer ${token}`;
  }
  return config;
});

/** Erreur normalisée transmise aux écrans puis à classifyServerError. */
export interface ApiError {
  status?: number;
  data?: unknown;
  network?: boolean;
  timeout?: boolean;
  message: string;
}

http.interceptors.response.use(
  (response) => response,
  (error: AxiosError) => {
    const normalized: ApiError = {
      status: error.response?.status,
      data: error.response?.data,
      network: !error.response,
      timeout: error.code === "ECONNABORTED",
      message: error.message,
    };
    if (normalized.status === 401) onUnauthorized();
    return Promise.reject(normalized);
  }
);

export class RouteNotPublishedError extends Error {
  constructor(public readonly route: RouteKey) {
    super(`La route ${ROUTES[route].method} ${ROUTES[route].path} n'est pas encore servie par le backend.`);
  }
}

interface CallOptions {
  params?: Record<string, string | number>;
  query?: Record<string, string | number | boolean | undefined>;
  body?: unknown;
}

/** Pas de réponse du serveur (coupure réseau, délai dépassé) : cas « hors ligne ». */
export const isNetworkError = (e: unknown): boolean => {
  const err = e as Partial<ApiError> | undefined;
  return !!err && typeof err === "object" && (err.network === true || err.timeout === true);
};

const cacheKey = (url: string, query?: CallOptions["query"]): string => {
  const q = Object.entries(query ?? {}).filter(([, v]) => v !== undefined && v !== "").sort(([a], [b]) => a.localeCompare(b));
  return q.length ? `${url}?${q.map(([k, v]) => `${k}=${v}`).join("&")}` : url;
};

/** Au-delà de ce délai, une lecture déjà en cache s'affiche tout de suite ; le serveur répond en arrière-plan. */
const DELAI_CACHE_MS = 4000;
const fraisJusqua = new Map<string, number>();
let onFreshData: () => void = () => {};
/** Branché par l'application : relit les écrans quand des données plus récentes arrivent. */
export const setOnFreshData = (f: () => void) => { onFreshData = f; };

async function lire<T>(key: RouteKey, url: string, options: CallOptions): Promise<T> {
  const ck = cacheKey(url, options.query);
  if (!isOnline()) {
    const c = await lireCache<T>(ck);
    if (c) { noteCache(c.at); return c.data; }
  }
  const reseau = http.request<T>({ method: "GET", url, params: options.query }).then(async (r) => {
    markOnline();
    await ecrireCache(ck, r.data);
    return r.data;
  });
  const cacheApresDelai = (Date.now() < (fraisJusqua.get(ck) ?? 0)) ? null
    : new Promise<{ data: T; at: string } | null>((resolve) => setTimeout(async () => resolve(await lireCache<T>(ck)), DELAI_CACHE_MS));
  try {
    if (!cacheApresDelai) return await reseau;
    const premier = await Promise.race([reseau.then((d) => ({ source: "reseau" as const, d })), cacheApresDelai.then((c) => ({ source: "cache" as const, c }))]);
    if (premier.source === "reseau") return premier.d;
    if (!premier.c) return await reseau;
    // Serveur lent (réveil de Render) : on affiche le cache, puis on relit quand la réponse arrive.
    reseau.then(() => { fraisJusqua.set(ck, Date.now() + 15000); onFreshData(); }).catch(() => {});
    return premier.c.data;
  } catch (e) {
    if (isNetworkError(e)) {
      markOffline();
      const c = await lireCache<T>(ck);
      if (c) { noteCache(c.at); return c.data; }
    }
    throw e;
  }
}

async function envoyer<T>(key: RouteKey, url: string, options: CallOptions, cle: string): Promise<T> {
  const route = ROUTES[key];
  const response = await http.request<T>({
    method: route.method, url, params: options.query, data: options.body,
    headers: { "X-Idempotency-Key": cle },
  });
  markOnline();
  return response.data;
}

/**
 * Appelle une route du contrat. Refuse toute route « N » non publiée.
 * Hors ligne : les lectures viennent du cache de l'appareil ; les demandes sont mises en file
 * (réponse { queued: true, message }) ; les autres écritures échouent avec une erreur réseau.
 */
export async function callRoute<T = unknown>(key: RouteKey, options: CallOptions = {}): Promise<T> {
  if (!isServed(key)) throw new RouteNotPublishedError(key);
  const route = ROUTES[key];
  const url = buildPath(key, options.params);
  if (route.method === "GET") return lire<T>(key, url, options);

  const cle = nouvelleCle();
  const enFile = peutAttendre(key);
  if (enFile && !isOnline()) return (await mettreEnFile(key, options, cle)) as T;
  try {
    return await envoyer<T>(key, url, options, cle);
  } catch (e) {
    if (isNetworkError(e)) {
      markOffline();
      if (enFile) return (await mettreEnFile(key, options, cle)) as T;
    }
    throw e;
  }
}

configurerFile({
  envoi: (op: OperationEnAttente) => {
    const key = op.routeKey as RouteKey;
    return envoyer(key, buildPath(key, op.options.params), op.options, op.cle);
  },
  estErreurReseau: isNetworkError,
});

// Hors ligne : on vérifie toutes les 15 s si le serveur répond de nouveau.
let sonde: ReturnType<typeof setInterval> | null = null;
onNetworkChange(() => {
  if (!isOnline() && !sonde) {
    sonde = setInterval(() => {
      http.get("/api/hello", { timeout: 10000 }).then(() => markOnline()).catch(() => {});
    }, 15000);
  } else if (isOnline() && sonde) {
    clearInterval(sonde);
    sonde = null;
  }
});
onReconnect(() => onFreshData());

/**
 * Réveil du serveur : sur l'offre gratuite de Render, il s'endort quand personne ne l'utilise
 * et met jusqu'à 2 à 3 minutes à redémarrer. Un seul appel en cours à la fois ; résout true
 * dès que le serveur répond, false s'il ne répond toujours pas après le délai.
 */
let reveil: Promise<boolean> | null = null;
export function reveillerServeur(delaiMs = 180000): Promise<boolean> {
  if (reveil) return reveil;
  const fin = Date.now() + delaiMs;
  reveil = (async () => {
    while (Date.now() < fin) {
      try {
        await http.get("/api/hello", { timeout: Math.max(5000, Math.min(60000, fin - Date.now())) });
        markOnline();
        return true;
      } catch (e) {
        const err = e as Partial<ApiError>;
        // Le serveur a répondu (même par une erreur) : il est réveillé.
        if (err && typeof err.status === "number" && err.status > 0) return true;
        await new Promise((r) => setTimeout(r, 4000));
      }
    }
    return false;
  })().finally(() => { setTimeout(() => { reveil = null; }, 0); });
  return reveil;
}

/** URL absolue d'une route servie (ex. export d'un bilan ouvert dans le navigateur). */
export function absoluteUrl(key: RouteKey, params: Record<string, string | number> = {},
  query: Record<string, string | undefined> = {}): string {
  const q = Object.entries(query).filter(([, v]) => v !== undefined && v !== "")
    .map(([k, v]) => `${encodeURIComponent(k)}=${encodeURIComponent(v as string)}`).join("&");
  return `${API_BASE_URL}${buildPath(key, params)}${q ? `?${q}` : ""}`;
}
