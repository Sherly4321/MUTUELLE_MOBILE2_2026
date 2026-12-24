/**
 * Types des objets renvoyés par le backend — recopiés des entités et DTO Java
 * (mutuelle_web/Backend_Mutuelle/src/main/java/com/mutuelle/api). Montants : nombres (BigDecimal
 * sérialisé par Jackson) ; dates : chaînes ISO (LocalDateTime).
 */
export interface Membre {
  id: string;
  nom: string;
  prenom: string;
  couriel: string;
  telephone: string;
  photo?: string | null;
  compteVerifie?: boolean;
  inscriptionPayee?: boolean;
  solidaritePayee?: boolean;
  detteSolidarite?: number;
  detteInscription?: number;
  /** Reste dû de renflouement (calculé à la clôture des exercices). */
  detteRenflouement?: number;
  /** Montant d'inscription en vigueur à l'adhésion. */
  montantInscriptionApplique?: number | null;
  epargne?: number;
  interet?: number;
  dette?: number;
  /** Statut du rapport : « En règle », « Insolvable », « Inactif »… (valeur serveur). */
  etat?: string;
  /** Message serveur pour un membre en « inscription caduque ». */
  messageEtat?: string | null;
  actif?: boolean;
  courielEnAttente?: string | null;
  expirationConfirmationCouriel?: string | null;
  dateCreation?: string;
  dateDerniereConnexion?: string | null;
  /** Renvoyé une seule fois, à la création du compte. */
  motDePasseInitial?: string;
  /** Membre parrain (réunion §3.11). */
  parrainId?: string | null;
}

export type IntitulePoste = "SECRETAIRE_GENERAL" | "TRESORIER" | "PRESIDENT" | string;

export interface Poste {
  id: string;
  intitule: IntitulePoste;
  description?: string;
  login: string;
  dateCreation?: string;
  dateDerniereConnexion?: string | null;
  membre?: Membre | null;
}

export interface LoginResponse<T = unknown> {
  success: boolean;
  message: string;
  data: T | null;
}

export type RaisonVersement = "inscription" | "epargne" | "solidarite" | "renflouement";
export type StatutVersement = "en_attente" | "accepte";

export interface Versement {
  id: string;
  montant: number;
  dateVersement: string;
  membre?: Membre | null;
  raison: RaisonVersement;
  statut: StatutVersement;
  description?: string | null;
}

export type StatutSortie =
  | "en_attente_secretaire_general"
  | "en_attente_tresorier"
  | "accepte_par_sg_refuse_par_tr"
  | "accepte_par_sg_accepte_par_tr"
  | "refuse_par_sg_accepte_par_tr"
  | "refuse_par_sg_refuse_par_tr";

export interface Sortie {
  id: string;
  montant: number;
  dateSortie: string;
  membre?: Membre | null;
  /** pret, retrait ou type d'aide (valeur serveur). */
  raison: string;
  statut: StatutSortie;
  /** Motif et durée souhaitée (demande d'emprunt). */
  motif?: string | null;
  dureeMois?: number | null;
}

export interface Pret {
  id: string;
  montant: number;
  datePret: string;
  membre?: Membre | null;
  raison?: string | null;
  montantARembourser?: number;
  dateEcheance?: string | null;
  statut?: string;
  dateRemboursement?: string | null;
  /** Nombre de pénalités de retard déjà ajoutées au montant à rembourser (backend V31). */
  penalitesAppliquees?: number | null;
  dateDernierePenalite?: string | null;
  /** Taux en vigueur le jour de l'emprunt (0.03 = 3 %). */
  tauxInteret?: number | null;
  /** Intérêt retenu à l'octroi (montant × taux). */
  interetRetenu?: number | null;
  /** Montant effectivement remis au membre. */
  montantRemis?: number | null;
}

export interface Remboursement {
  id: string;
  dateRemboursement: string;
  pret?: Pret | null;
  montant: number;
  statut?: string;
}

export type StatutSession = "PREVUE" | "TENUE" | "ANNULEE";

/** Session : réunion mensuelle d'un exercice (lot 11). */
export interface SessionReunion {
  id: string;
  exerciceId: string;
  numero: number;
  dateSession: string;
  lieu?: string | null;
  statut: StatutSession;
  notes?: string | null;
}

export interface Exercice {
  id: string;
  dateOuverture: string;
  dateFermeture?: string | null;
  /** Date de fin prévue : pas de clôture avant. */
  dateFinPrevue?: string | null;
  statut: string;
}

export interface ParametresGeneraux {
  id: string;
  montantInscription: number;
  mensualiteRenflouement: number;
  nbMoisRenflouement: number;
  complementRenflouement: number;
  forfaitRenflouement: number;
  montantSolidarite: number;
  tauxInteretEmprunts: number;
  montantPenaliteRetard: number;
  facteurEmprunt: number;
  dureeMaximaleEmprunt: number;
  caisseInscriptions: number;
  caisseSolidarites: number;
  caisseEpargnes: number;
  /** Intérêts des emprunts en attente de la répartition mensuelle. */
  interetsARepartir?: number;
  singletonGuard?: number;
}

export type NatureDepense = "AGAPE" | "PRIME_BUREAU" | "AUTRE_FONCTIONNEMENT";

export interface Depense {
  id: string;
  nature: NatureDepense;
  montant: number;
  libelle?: string | null;
  dateDepense: string;
}

export interface Renflouement {
  id: string;
  membre?: Membre | null;
  exerciceId?: string | null;
  partSolidarite: number;
  partInscription: number;
  payeSolidarite: number;
  payeInscription: number;
  resteSolidarite: number;
  resteInscription: number;
  reste: number;
  dateCalcul: string;
}

export interface RenflouementCalcul {
  exerciceId: string;
  totalAssistances: number;
  totalFonctionnement: number;
  nbMembresAJour: number;
  partSolidarite: number;
  partInscription: number;
  partTotale: number;
  dejaCalcule: boolean;
}

export interface RepartitionInteret {
  id: string;
  mois: string;
  montant: number;
  distribue: number;
  reliquat: number;
  nbBeneficiaires: number;
  dateRepartition: string;
}

export interface InteretsEtat {
  interetsARepartir: number;
  repartitions: RepartitionInteret[];
}

export interface RecouvrementResultat {
  preleveSolidarite: number;
  preleveRenflouement: number;
  epargneRestante: number;
  detteRestante: number;
  message: string;
}

export interface ParametresAide {
  id: string;
  typeAide: string;
  montant: number;
}

export interface EligibilityResponse {
  eligible: boolean;
  message?: string | null;
  montantMaximum?: number | null;
  facteurEmprunt?: number | null;
}

export interface SoldeTotalResponse {
  epargne: number;
  interet: number;
  soldeTotal: number;
}

export interface DettesResponse {
  membreId: string;
  detteSolidarite: number;
  detteRenflouement: number;
  detteEmprunt: number;
  detteInscription: number;
  total: number;
}

export interface OperationResponse {
  id: string;
  type: string;
  sens: string;
  caisse: string;
  montant: number;
  membreId?: string | null;
  membreNom?: string | null;
  exerciceId?: string | null;
  sessionId?: string | null;
  referenceType?: string | null;
  referenceId?: string | null;
  operationParenteId?: string | null;
  libelle?: string | null;
  dateOperation: string;
}

export interface BilanResponse {
  portee: string;
  porteeId?: string | null;
  porteeLibelle?: string | null;
  periode?: { debut?: string | null; fin?: string | null } | null;
  natures: { type: string; sens: string; montant: number; nombre: number }[];
  totalEntrees: number;
  totalSorties: number;
  resultat: number;
  /** Caisses, trésor, effectifs et prêts : portée globale seulement. */
  caisses?: { inscription: number; solidarite: number; epargne: number; total: number } | null;
  tresor?: { totalEpargnes: number; totalInterets: number } | null;
  dettes?: { detteInscription: number; detteSolidarite: number; detteRenflouement?: number; detteEmprunt: number; total: number } | null;
  effectifs?: { total: number; actifs: number; inactifs: number } | null;
  pretsEnCours?: { nombre: number; montantTotal: number; resteDu: number } | null;
  session?: { agapePreleve: number; aidesVersees: number; interetsAccumules: number; interetsRedistribues: number } | null;
  calculeLe?: string;
}
/** Bilan global : le serveur renvoie toujours ces blocs, absents du bilan d'un exercice. */
export type BilanGlobal = BilanResponse & {
  [K in "caisses" | "tresor" | "dettes" | "effectifs" | "pretsEnCours"]-?: NonNullable<BilanResponse[K]>;
};

/** Demande d'adhésion en ligne (réunion §3.11). */
export type StatutAdhesion = "EN_ATTENTE" | "VALIDEE" | "REJETEE";
export interface DemandeAdhesion {
  id: string;
  nom: string;
  prenom?: string | null;
  couriel: string;
  telephone: string;
  message?: string | null;
  parrainId?: string | null;
  parrainNom?: string | null;
  statut: StatutAdhesion;
  motifRejet?: string | null;
  membreId?: string | null;
  dateDemande: string;
  dateTraitement?: string | null;
}
export interface DemandeAdhesionForm {
  nom: string;
  prenom?: string;
  couriel: string;
  telephone: string;
  parrain?: string;
  message?: string;
}

/** Notification enregistrée sur le serveur (réunion §3.12). */
export interface NotificationItem {
  id: string;
  titre: string;
  message: string;
  lien?: string | null;
  lu: boolean;
  dateCreation: string;
}

/** Message de la messagerie du bureau (réunion §3.12). */
export interface MessageBureau {
  id: string;
  posteId: string;
  contenu: string;
  dateEnvoi: string;
  auteurPoste?: string | null;
  auteurNom?: string | null;
}

/** Assistant (réunion §3.13). */
export interface AssistantEtat { disponible: boolean; mode: string; suggestions: string[] }
export interface AssistantReponse { intention: string; reponse: string; suggestions: string[] }

/** Suivi annuel (réunion §3.3) : versé et dette de l'exercice passé, versé et dette de l'exercice actuel. */
export interface SuiviPoste { etatPrecedent: number; dettePrecedente: number; verse: number; dette: number; formuleReunion: number }
export interface SuiviLigne { membreId: string; nom: string; prenom?: string | null; etat?: string | null; solidarite: SuiviPoste; renflouement: SuiviPoste }
export interface SuiviAnnuel {
  exerciceId: string; dateOuverture: string; exercicePrecedentId?: string | null; dateOuverturePrecedent?: string | null;
  enCours: boolean; lignes: SuiviLigne[];
}
