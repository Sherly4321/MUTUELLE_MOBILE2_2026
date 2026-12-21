/**
 * Registre unique des fonctions du hub (Gestion / Consultation).
 * Une fonction est « servie » si toutes ses routes principales existent dans le backend connecté ;
 * sinon elle affiche le badge « En attente de contrat » et n'émet aucun appel.
 */
import type { IconName } from "../components/ui/Icon";
import { RouteKey, isServed } from "../api/contract";
import type { Tone } from "../theme/tokens";

export type FeatureKey =
  | "membres" | "adhesions" | "inscriptions" | "solidarite" | "epargne" | "prets" | "remboursements" | "assistance"
  | "messagerie" | "sessions" | "exercices" | "renflouement" | "depenses" | "bilans" | "historique" | "parametres";

export interface Feature {
  key: FeatureKey;
  label: string;
  description: string;
  icon: IconName;
  tone: Tone;
  lot: string;
  /** Routes indispensables à l'écran. */
  routes: RouteKey[];
}

export const FEATURES: Feature[] = [
  { key: "membres", label: "Membres", description: "Fiches, création, désactivation", icon: "users", tone: "mint", lot: "L2", routes: ["membres", "membre"] },
  { key: "adhesions", label: "Demandes d'adhésion", description: "Formulaire en ligne, validation, parrainage", icon: "user-check", tone: "blue", lot: "L3", routes: ["adhesions", "validerAdhesion"] },
  { key: "inscriptions", label: "Inscriptions", description: "Adhésions et frais d'inscription", icon: "user-plus", tone: "blue", lot: "L3", routes: ["versements", "versementInscription"] },
  { key: "solidarite", label: "Solidarité", description: "Cotisations par tranches", icon: "heart", tone: "lavender", lot: "L4", routes: ["versements", "versementSolidarite"] },
  { key: "epargne", label: "Épargne", description: "Dépôts et retraits", icon: "briefcase", tone: "mint", lot: "L10", routes: ["versements", "versementEpargne", "demandeRetrait"] },
  { key: "prets", label: "Emprunts", description: "Demandes, validations, pénalités", icon: "credit-card", tone: "peach", lot: "L7", routes: ["prets", "demandePret", "sortiesEnAttenteSg"] },
  { key: "remboursements", label: "Remboursements", description: "Par prêt, validation", icon: "repeat", tone: "blue", lot: "L8", routes: ["remboursementsEnAttente", "creerRemboursement"] },
  { key: "assistance", label: "Assistance", description: "Types d'aide et demandes", icon: "life-buoy", tone: "lavender", lot: "L9", routes: ["typesAide", "demandeAide"] },
  { key: "messagerie", label: "Messagerie du bureau", description: "Échanges entre membres du bureau", icon: "message-square", tone: "mint", lot: "L3", routes: ["messagesBureau", "envoyerMessageBureau"] },
  { key: "sessions", label: "Sessions", description: "Session active, planifiée, clôturée", icon: "calendar", tone: "blue", lot: "L5", routes: ["sessions", "sessionActive", "creerSession"] },
  { key: "exercices", label: "Exercices", description: "Ouverture et clôture", icon: "archive", tone: "peach", lot: "L6", routes: ["exercices", "exerciceEnCours"] },
  { key: "renflouement", label: "Renflouement", description: "Parts de fin d'exercice, paiements, recouvrement", icon: "refresh-cw", tone: "peach", lot: "L11", routes: ["renflouements", "versementRenflouement"] },
  { key: "depenses", label: "Dépenses", description: "Agapé, prime du bureau, fonctionnement", icon: "shopping-bag", tone: "lavender", lot: "L11", routes: ["depenses", "creerDepense"] },
  { key: "bilans", label: "Rapports financiers", description: "Bilans et export", icon: "bar-chart-2", tone: "lavender", lot: "L12", routes: ["bilanGlobal", "bilanExercice"] },
  { key: "historique", label: "Historique", description: "Journal des opérations", icon: "clock", tone: "mint", lot: "L16", routes: ["operations"] },
  { key: "parametres", label: "Paramètres", description: "Montants, taux, caisses, apparence", icon: "sliders", tone: "blue", lot: "L13", routes: ["parametres"] },
];

export const isFeatureServed = (f: Feature) => f.routes.every(isServed);
export const getFeature = (key: string): Feature => {
  const f = FEATURES.find((x) => x.key === key);
  if (!f) throw new Error(`Fonction inconnue : ${key}`);
  return f;
};
