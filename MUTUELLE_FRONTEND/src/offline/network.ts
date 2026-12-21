/**
 * État hors ligne de l'application (« hors ligne d'abord »).
 * Aucune dépendance : en ligne / hors ligne est déduit des réponses du serveur
 * (et des événements online/offline du navigateur sur le web).
 */
import { useSyncExternalStore } from "react";

export interface EchecSynchro { id: string; libelle: string; message: string; date: string }

export interface OfflineState {
  online: boolean;
  /** Date des données affichées quand elles viennent du cache (hors ligne). */
  donneesDu: string | null;
  /** Opérations en attente d'envoi. */
  enAttente: number;
  synchronisation: boolean;
  /** Opérations refusées par le serveur pendant la synchronisation. */
  echecs: EchecSynchro[];
}

let state: OfflineState = { online: true, donneesDu: null, enAttente: 0, synchronisation: false, echecs: [] };
const listeners = new Set<() => void>();
const onlineListeners = new Set<() => void>();

function set(patch: Partial<OfflineState>) {
  const next = { ...state, ...patch };
  const redevenuEnLigne = !state.online && next.online;
  state = next;
  listeners.forEach((l) => l());
  if (redevenuEnLigne) onlineListeners.forEach((l) => l());
}

export const offlineState = (): OfflineState => state;
export const isOnline = (): boolean => state.online;
export const subscribe = (l: () => void) => { listeners.add(l); return () => { listeners.delete(l); }; };
/** Appelé à chaque retour du réseau (déclenche la synchronisation). */
export const onReconnect = (l: () => void) => { onlineListeners.add(l); return () => { onlineListeners.delete(l); }; };

export function markOnline() {
  if (!state.online || state.donneesDu) set({ online: true, donneesDu: null });
}
export function markOffline() {
  if (state.online) set({ online: false });
}
export function noteCache(date: string) {
  if (!state.donneesDu || date < state.donneesDu) set({ donneesDu: date });
}
export const setEnAttente = (n: number) => set({ enAttente: n });
export const setSynchronisation = (v: boolean) => set({ synchronisation: v });
export const setEchecs = (echecs: EchecSynchro[]) => set({ echecs });

export function useOffline(): OfflineState {
  return useSyncExternalStore(subscribe, offlineState, offlineState);
}

// Navigateur : événements réseau natifs.
const w = globalThis as unknown as { addEventListener?: (t: string, f: () => void) => void; navigator?: { onLine?: boolean } };
if (typeof w.addEventListener === "function") {
  w.addEventListener("offline", markOffline);
  w.addEventListener("online", () => set({ online: true }));
  if (w.navigator?.onLine === false) state = { ...state, online: false };
}
