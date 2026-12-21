/**
 * File d'attente des opérations faites hors ligne (« hors ligne d'abord »).
 * Seules les DEMANDES peuvent attendre (versements à valider, demandes d'emprunt, d'aide ou de retrait,
 * messages du bureau, demande d'adhésion) : rien n'engage une caisse avant validation par le bureau.
 * Les validations, la clôture d'exercice, le recouvrement… exigent le réseau.
 * Chaque opération garde sa clé X-Idempotency-Key : un renvoi ne crée jamais de doublon.
 */
import AsyncStorage from "@react-native-async-storage/async-storage";
import { EchecSynchro, isOnline, markOffline, markOnline, offlineState, onReconnect, setEchecs, setEnAttente, setSynchronisation } from "./network";

export const LIBELLES_FILE: Record<string, string> = {
  versementInscription: "Versement d'inscription",
  versementSolidarite: "Versement de solidarité",
  versementEpargne: "Dépôt d'épargne",
  versementRenflouement: "Paiement de renflouement",
  demandePret: "Demande d'emprunt",
  demandeAide: "Demande d'aide",
  demandeRetrait: "Demande de retrait",
  envoyerMessageBureau: "Message au bureau",
  soumettreAdhesion: "Demande d'adhésion",
};
export const peutAttendre = (routeKey: string): boolean => routeKey in LIBELLES_FILE;

export interface OperationEnAttente {
  id: string;
  routeKey: string;
  options: { params?: Record<string, string | number>; query?: Record<string, string | number | boolean | undefined>; body?: unknown };
  cle: string;
  date: string;
}

export interface ResultatEnFile { success: true; queued: true; message: string }

/** Envoi réel, fourni par le client HTTP (évite une dépendance circulaire). */
type Envoi = (op: OperationEnAttente) => Promise<unknown>;
type ErreurReseau = (e: unknown) => boolean;
let envoi: Envoi | null = null;
let estErreurReseau: ErreurReseau = () => false;
let apresSynchro: () => void = () => {};

const KEY_FILE = "mutuelle.outbox";
const KEY_ECHECS = "mutuelle.outbox.echecs";
let file: OperationEnAttente[] = [];
let charge = false;
let enCours = false;

export function configurerFile(o: { envoi: Envoi; estErreurReseau: ErreurReseau; apresSynchro?: () => void }) {
  envoi = o.envoi;
  estErreurReseau = o.estErreurReseau;
  if (o.apresSynchro) apresSynchro = o.apresSynchro;
}
export const surSynchro = (f: () => void) => { apresSynchro = f; };

async function charger() {
  if (charge) return;
  charge = true;
  try {
    file = JSON.parse((await AsyncStorage.getItem(KEY_FILE)) || "[]");
    setEchecs(JSON.parse((await AsyncStorage.getItem(KEY_ECHECS)) || "[]"));
  } catch {
    file = [];
  }
  setEnAttente(file.length);
}
async function sauver() {
  setEnAttente(file.length);
  await AsyncStorage.setItem(KEY_FILE, JSON.stringify(file)).catch(() => {});
}

export const nouvelleCle = (): string =>
  `mm-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 10)}${Math.random().toString(36).slice(2, 6)}`;

export async function mettreEnFile(routeKey: string, options: OperationEnAttente["options"], cle: string): Promise<ResultatEnFile> {
  await charger();
  file.push({ id: cle, routeKey, options, cle, date: new Date().toISOString() });
  await sauver();
  return {
    success: true,
    queued: true,
    message: `Vous êtes hors ligne : « ${LIBELLES_FILE[routeKey] ?? "Opération"} » est enregistré(e) sur l'appareil et sera envoyé(e) automatiquement au retour du réseau.`,
  };
}

const messageDe = (e: unknown): string => {
  const d = (e as { data?: { message?: unknown } })?.data;
  return typeof d?.message === "string" && d.message.length < 300 ? d.message : "Le serveur a refusé l'opération.";
};

/** Envoie les opérations en attente, dans l'ordre. S'arrête à la première coupure réseau. */
export async function synchroniser(): Promise<void> {
  await charger();
  if (enCours || !envoi || file.length === 0) return;
  enCours = true;
  setSynchronisation(true);
  let envoyees = 0;
  try {
    while (file.length > 0) {
      const op = file[0];
      try {
        await envoi(op);
        markOnline();
      } catch (e) {
        if (estErreurReseau(e)) {
          markOffline();
          break;
        }
        // Refus du serveur (ex. membre devenu inéligible) : retiré de la file, signalé à l'utilisateur.
        const echec: EchecSynchro = { id: op.id, libelle: LIBELLES_FILE[op.routeKey] ?? "Opération", message: messageDe(e), date: new Date().toISOString() };
        const echecs = [echec, ...offlineState().echecs].slice(0, 20);
        setEchecs(echecs);
        await AsyncStorage.setItem(KEY_ECHECS, JSON.stringify(echecs)).catch(() => {});
      }
      file.shift();
      envoyees++;
      await sauver();
    }
  } finally {
    enCours = false;
    setSynchronisation(false);
    if (envoyees > 0) apresSynchro();
  }
}

export async function oublierEchec(id: string) {
  const echecs = offlineState().echecs.filter((e) => e.id !== id);
  setEchecs(echecs);
  await AsyncStorage.setItem(KEY_ECHECS, JSON.stringify(echecs)).catch(() => {});
}

/** Démarrage : relit la file et tente l'envoi ; puis à chaque retour du réseau et toutes les 20 s. */
export function demarrerFile() {
  charger().then(() => { if (isOnline()) synchroniser(); });
  onReconnect(() => { synchroniser(); });
  setInterval(() => {
    if (file.length > 0) synchroniser();
  }, 20000);
}
