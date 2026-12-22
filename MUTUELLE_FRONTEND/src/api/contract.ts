/**
 * Contrat API du frontend — aligné sur les routes RÉELLEMENT servies par le backend
 * `mutuelle_web/Backend_Mutuelle` (75 routes, relevé du 15/12/2026), complétées par les routes
 * du document « 02 — Contrat API commun » que ce backend ne sert pas encore (served: false).
 *
 * Règles :
 *  - aucun écran n'écrit d'URL : tout passe par une clé de ROUTES et callRoute() ;
 *  - une route non servie n'est JAMAIS appelée : l'écran affiche « En attente de contrat ».
 *  - les écarts de nommage avec le document de contrat sont listés dans docs/CONTRAT_FRONTEND.md.
 */
export type HttpMethod = "GET" | "POST" | "PUT" | "PATCH" | "DELETE";

export interface ContractRoute {
  method: HttpMethod;
  path: string;
  /** La route existe dans le backend connecté. */
  served: boolean;
  lot: string;
}

const r = (method: HttpMethod, path: string, lot: string, served = true): ContractRoute => ({ method, path, served, lot });

export const ROUTES = {
  // Authentification
  loginMembre: r("POST", "/api/auth/login-membre", "L1"),
  loginAdministration: r("POST", "/api/auth/login-administration", "L1"),
  moi: r("GET", "/api/auth/moi", "L1", false),
  deconnexion: r("POST", "/api/auth/deconnexion", "L1", false),
  loginPin: r("POST", "/api/auth/login-pin", "L15", false),

  // Membres et profil
  membres: r("GET", "/api/membres", "L2"),
  membre: r("GET", "/api/membres/{id}", "L2"),
  creerMembre: r("POST", "/api/membres", "L2"),
  modifierMembre: r("PUT", "/api/membres/{id}", "L2"),
  desactiverMembre: r("PATCH", "/api/membres/{id}/desactiver", "L2"),
  reactiverMembre: r("PATCH", "/api/membres/{id}/reactiver", "L2"),
  demandeCouriel: r("POST", "/api/membres/{id}/couriel/demande", "L2"),
  confirmerCouriel: r("POST", "/api/membres/{id}/couriel/confirmer", "L2"),
  modifierMotDePasse: r("POST", "/api/membres/{id}/modifier-mot-de-passe", "L15"),
  definirPin: r("POST", "/api/membres/{id}/definir-pin", "L15", false),
  dettesMembre: r("GET", "/api/membres/{id}/dettes", "L16"),
  soldeTotal: r("GET", "/api/membres/{membreId}/solde-total", "L10"),
  sortiesMembre: r("GET", "/api/membres/{membreId}/sorties", "L7"),
  pretsMembre: r("GET", "/api/membres/{membreId}/prets", "L7"),
  eligibleAide: r("GET", "/api/membres/{membreId}/eligible-aide", "L9"),
  eligiblePret: r("GET", "/api/membres/{membreId}/eligible-pret", "L7"),

  // Versements (inscription, solidarité, épargne)
  versements: r("GET", "/api/versements", "L10"),
  versementsMembre: r("GET", "/api/versements/membre/{membreId}", "L10"),
  versementsEnAttente: r("GET", "/api/versements/en-attente", "L10"),
  versementInscription: r("POST", "/api/versements/inscription", "L3"),
  versementSolidarite: r("POST", "/api/versements/solidarite", "L4"),
  versementEpargne: r("POST", "/api/versements/epargne", "L10"),
  versementRenflouement: r("POST", "/api/versements/renflouement", "L11"),
  accepterVersement: r("POST", "/api/versements/{id}/accepter", "L10"),
  refuserVersement: r("POST", "/api/versements/{id}/refuser", "L10"),

  // Sorties (prêts, retraits, aides)
  sorties: r("GET", "/api/sorties", "L7"),
  sortiesEnAttenteSg: r("GET", "/api/sorties/en-attente-sg", "L7"),
  sortiesEnAttenteTr: r("GET", "/api/sorties/en-attente-tr", "L7"),
  demandePret: r("POST", "/api/sorties/demande-pret", "L7"),
  demandeRetrait: r("POST", "/api/sorties/demande-retrait", "L10"),
  demandeAide: r("POST", "/api/sorties/demande-aide", "L9"),
  accepterSg: r("POST", "/api/sorties/{id}/accepter-sg", "L7"),
  refuserSg: r("POST", "/api/sorties/{id}/refuser-sg", "L7"),
  accepterTr: r("POST", "/api/sorties/{id}/accepter-tr", "L7"),
  refuserTr: r("POST", "/api/sorties/{id}/refuser-tr", "L7"),
  confirmerMembre: r("POST", "/api/sorties/{id}/confirmer-membre", "L7"),

  // Prêts et remboursements
  prets: r("GET", "/api/prets", "L7"),
  pret: r("GET", "/api/prets/{id}", "L8", false),
  remboursementsPret: r("GET", "/api/prets/{id}/remboursements", "L8"),
  verifierEcheances: r("POST", "/api/prets/verifier-echeances", "L7"),
  appliquerPenalite: r("POST", "/api/prets/{id}/appliquer-penalite", "L7"),
  creerRemboursement: r("POST", "/api/remboursements", "L8"),
  remboursementsEnAttente: r("GET", "/api/remboursements/en-attente", "L8"),
  validerRemboursement: r("POST", "/api/remboursements/{id}/valider", "L8"),
  refuserRemboursement: r("POST", "/api/remboursements/{id}/refuser", "L8"),

  // Exercices
  exercices: r("GET", "/api/exercices", "L6"),
  exerciceEnCours: r("GET", "/api/exercices/en-cours", "L6"),
  ouvrirExercice: r("POST", "/api/exercices/ouvrir", "L6"),
  ouvrirExerciceForce: r("POST", "/api/exercices/ouvrir-force", "L6"),
  parametrerExercice: r("POST", "/api/exercices/en-cours/parametrer", "L6"),
  // Pas de clôture manuelle : l'exercice se clôture de lui-même à sa date de fin (lot 11).
  cloturerExercice: r("POST", "/api/exercices/cloturer", "L6", false),

  // Sessions : réunions mensuelles de l'exercice (lot 11)
  sessions: r("GET", "/api/sessions", "L5"),
  creerSession: r("POST", "/api/sessions", "L5"),
  modifierSession: r("PUT", "/api/sessions/{id}", "L5"),

  // Renflouement : calculé à la clôture de l'exercice (paiement : versementRenflouement)
  renflouements: r("GET", "/api/renflouements", "L11"),
  simulationRenflouement: r("GET", "/api/renflouements/simulation", "L11"),
  calculerRenflouement: r("POST", "/api/renflouements/calculer", "L11", false),
  paiementRenflouement: r("POST", "/api/renflouements/paiement", "L11", false),

  // Dépenses de fonctionnement (agapé, prime du bureau…) sur la caisse d'inscription
  depenses: r("GET", "/api/depenses", "L11"),
  creerDepense: r("POST", "/api/depenses", "L11"),

  // Intérêts de l'épargne (répartition mensuelle) et recouvrement sur l'épargne
  interets: r("GET", "/api/interets", "L10"),
  repartirInterets: r("POST", "/api/interets/repartir", "L10"),
  recouvrerSurEpargne: r("POST", "/api/membres/{id}/recouvrer-sur-epargne", "L11"),

  // Bilans
  bilanGlobal: r("GET", "/api/bilan/global", "L12"),
  bilanExercice: r("GET", "/api/bilan/exercice/{id}", "L12"),
  bilanSession: r("GET", "/api/bilan/session/{id}", "L12"),
  exportBilan: r("GET", "/api/bilan/{portee}/{id}/export", "L12"),
  // Documents PDF / Word (lot 12) : téléchargés, ouverts hors de l'application.
  document: r("GET", "/api/documents/{type}", "L12"),

  // Journal des opérations
  operations: r("GET", "/api/operations", "L16"),
  operationsMembre: r("GET", "/api/operations/membre/{membreId}", "L16"),
  operation: r("GET", "/api/operations/{id}", "L16"),
  ecrituresFilles: r("GET", "/api/operations/{id}/ecritures-filles", "L16"),

  // Demandes d'adhésion (réunion §3.11) — POST public, le reste réservé au SG
  soumettreAdhesion: r("POST", "/api/adhesions", "L3"),
  adhesions: r("GET", "/api/adhesions", "L3"),
  validerAdhesion: r("POST", "/api/adhesions/{id}/valider", "L3"),
  rejeterAdhesion: r("POST", "/api/adhesions/{id}/rejeter", "L3"),

  // Notifications (réunion §3.12) — destinataire passé en paramètre (membreId, role)
  notifications: r("GET", "/api/notifications", "L3"),
  notificationLue: r("POST", "/api/notifications/{id}/lu", "L3"),
  notificationsToutLu: r("POST", "/api/notifications/tout-lu", "L3"),

  // Suivi annuel solidarité / renflouement (réunion §3.3)
  suiviAnnuel: r("GET", "/api/exercices/{id}/suivi-annuel", "L12"),

  // Messagerie du bureau (réunion §3.12)
  messagesBureau: r("GET", "/api/bureau/messages", "L3"),
  envoyerMessageBureau: r("POST", "/api/bureau/messages", "L3"),

  // Paramètres, postes, types d'aide
  parametres: r("GET", "/api/parametres", "L13"),
  modifierParametres: r("PUT", "/api/parametres", "L13"),
  typesAide: r("GET", "/api/aides-parametres", "L9"),
  creerTypeAide: r("POST", "/api/aides-parametres", "L9"),
  modifierTypeAide: r("PUT", "/api/aides-parametres/{id}", "L9"),
  supprimerTypeAide: r("DELETE", "/api/aides-parametres/{id}", "L9"),
  postes: r("GET", "/api/postes", "L13"),

  // Assistant (réunion §3.13) — réponses par règles côté serveur, aucune clé côté client
  assistantEtat: r("GET", "/api/assistant/etat", "L14"),
  assistantMessage: r("POST", "/api/assistant/message", "L14"),

  hello: r("GET", "/api/hello", "Transverse"),
} satisfies Record<string, ContractRoute>;

export type RouteKey = keyof typeof ROUTES;

export const isServed = (key: RouteKey): boolean => ROUTES[key].served;

/** Remplace les paramètres de chemin : buildPath("membre", { id: "42" }) → /api/membres/42 */
export function buildPath(key: RouteKey, params: Record<string, string | number> = {}): string {
  return ROUTES[key].path.replace(/\{(\w+)\}/g, (_, name: string) => {
    const value = params[name];
    if (value === undefined) throw new Error(`Paramètre « ${name} » manquant pour la route ${key}`);
    return encodeURIComponent(String(value));
  });
}
