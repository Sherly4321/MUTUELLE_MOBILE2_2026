/**
 * Services par domaine : une fonction = une route du contrat (src/api/contract.ts).
 * Aucun calcul financier ici : on transmet et on relit ce que le serveur calcule.
 */
import { callRoute } from "../api/client";
import type {
  SessionReunion,
  BilanGlobal, BilanResponse, Depense, DettesResponse, EligibilityResponse, Exercice, InteretsEtat, LoginResponse, Membre, NatureDepense, OperationResponse,
  ParametresAide, ParametresGeneraux, Pret, Poste, RaisonVersement, RecouvrementResultat, Remboursement, Renflouement, RenflouementCalcul,
  RepartitionInteret, Sortie, SoldeTotalResponse, Versement, DemandeAdhesion, DemandeAdhesionForm, StatutAdhesion, NotificationItem, MessageBureau, AssistantEtat, AssistantReponse, SuiviAnnuel,
} from "../types";

const id = (value: string) => ({ id: value });
const membreId = (value: string) => ({ membreId: value });

export const authApi = {
  loginMembre: (login: string, password: string) =>
    callRoute<LoginResponse<Membre>>("loginMembre", { body: { login, password } }),
  loginAdministration: (login: string, password: string) =>
    callRoute<LoginResponse<Poste>>("loginAdministration", { body: { login, password } }),
};

export const membresApi = {
  lister: () => callRoute<Membre[]>("membres"),
  lire: (mid: string) => callRoute<Membre>("membre", { params: id(mid) }),
  creer: (body: { nom: string; prenom: string; couriel: string; telephone: string; inscriptionPayee?: boolean }) =>
    callRoute<Membre>("creerMembre", { body }),
  modifier: (mid: string, body: { nom: string; prenom: string; couriel: string; telephone: string; photo?: string | null }) =>
    callRoute<Membre>("modifierMembre", { params: id(mid), body }),
  desactiver: (mid: string) => callRoute("desactiverMembre", { params: id(mid) }),
  reactiver: (mid: string) => callRoute("reactiverMembre", { params: id(mid) }),
  demanderCouriel: (mid: string, nouvelleCouriel: string) =>
    callRoute("demandeCouriel", { params: id(mid), body: { nouvelleCouriel } }),
  confirmerCouriel: (mid: string, code: string) => callRoute("confirmerCouriel", { params: id(mid), body: { code } }),
  modifierMotDePasse: (mid: string, ancienMotDePasse: string, nouveauMotDePasse: string) =>
    callRoute("modifierMotDePasse", { params: id(mid), body: { ancienMotDePasse, nouveauMotDePasse } }),
  dettes: (mid: string) => callRoute<DettesResponse>("dettesMembre", { params: id(mid) }),
  soldeTotal: (mid: string) => callRoute<SoldeTotalResponse>("soldeTotal", { params: membreId(mid) }),
  sorties: (mid: string) => callRoute<Sortie[]>("sortiesMembre", { params: membreId(mid) }),
  prets: (mid: string) => callRoute<Pret[]>("pretsMembre", { params: membreId(mid) }),
  eligibiliteAide: (mid: string) => callRoute<EligibilityResponse>("eligibleAide", { params: membreId(mid) }),
  eligibilitePret: (mid: string) => callRoute<EligibilityResponse>("eligiblePret", { params: membreId(mid) }),
};

export const versementsApi = {
  lister: (raison?: RaisonVersement) => callRoute<Versement[]>("versements", { query: { raison } }),
  duMembre: (mid: string, raison?: RaisonVersement) =>
    callRoute<Versement[]>("versementsMembre", { params: membreId(mid), query: { raison } }),
  enAttente: () => callRoute<Versement[]>("versementsEnAttente"),
  inscription: (mid: string, montant: number) => callRoute("versementInscription", { body: { membreId: mid, montant } }),
  solidarite: (mid: string, montant: number) => callRoute("versementSolidarite", { body: { membreId: mid, montant } }),
  epargne: (mid: string, montant: number) => callRoute("versementEpargne", { body: { membreId: mid, montant } }),
  renflouement: (mid: string, montant: number) => callRoute("versementRenflouement", { body: { membreId: mid, montant } }),
  accepter: (vid: string) => callRoute("accepterVersement", { params: id(vid) }),
  refuser: (vid: string) => callRoute("refuserVersement", { params: id(vid) }),
};

export const sortiesApi = {
  lister: () => callRoute<Sortie[]>("sorties"),
  enAttentePremierNiveau: () => callRoute<Sortie[]>("sortiesEnAttenteSg"),
  enAttenteSecondNiveau: () => callRoute<Sortie[]>("sortiesEnAttenteTr"),
  demandePret: (mid: string, montant: number, motif?: string, dureeMois?: number) =>
    callRoute("demandePret", { body: { membreId: mid, montant, motif, dureeMois } }),
  demandeRetrait: (mid: string, montant: number) => callRoute("demandeRetrait", { body: { membreId: mid, montant } }),
  demandeAide: (mid: string, typeAide: string) => callRoute("demandeAide", { body: { membreId: mid, typeAide } }),
  accepterPremierNiveau: (sid: string) => callRoute("accepterSg", { params: id(sid) }),
  refuserPremierNiveau: (sid: string) => callRoute("refuserSg", { params: id(sid) }),
  accepterSecondNiveau: (sid: string) => callRoute("accepterTr", { params: id(sid) }),
  refuserSecondNiveau: (sid: string) => callRoute("refuserTr", { params: id(sid) }),
  confirmerMembre: (sid: string) => callRoute("confirmerMembre", { params: id(sid) }),
};

export const pretsApi = {
  lister: () => callRoute<Pret[]>("prets"),
  remboursements: (pid: string) => callRoute<Remboursement[]>("remboursementsPret", { params: id(pid) }),
  appliquerPenalite: (pid: string) => callRoute("appliquerPenalite", { params: id(pid) }),
  verifierEcheances: () => callRoute("verifierEcheances"),
};

export const remboursementsApi = {
  enAttente: () => callRoute<Remboursement[]>("remboursementsEnAttente"),
  creer: (pretId: string, montant: number) => callRoute("creerRemboursement", { body: { pretId, montant } }),
  valider: (rid: string) => callRoute("validerRemboursement", { params: id(rid) }),
  refuser: (rid: string) => callRoute("refuserRemboursement", { params: id(rid) }),
};

export const exercicesApi = {
  lister: () => callRoute<Exercice[]>("exercices"),
  enCours: () => callRoute<Exercice>("exerciceEnCours"),
  /** Dates au format AAAA-MM-JJ ; jour et heure des réunions mensuelles, lieu habituel. Clôture automatique à la date de fin. */
  ouvrir: (p: OuvertureExercice) => callRoute("ouvrirExercice", { body: p }),
  /** Exercice ouvert sans date de fin : fixer une fois la date de fin et les réunions. */
  parametrer: (p: Omit<OuvertureExercice, "dateDebut">) => callRoute("parametrerExercice", { body: p }),
};

export interface OuvertureExercice { dateDebut: string; dateFin: string; jourSession?: number; heureSession?: number; lieu?: string }

export const sessionsApi = {
  lister: (exerciceId?: string) => callRoute<SessionReunion[]>("sessions", { query: { exerciceId } }),
  ajouter: (body: { date: string; lieu?: string; notes?: string }) => callRoute<SessionReunion>("creerSession", { body }),
  modifier: (sid: string, body: { date?: string; lieu?: string; notes?: string; statut?: string }) =>
    callRoute<SessionReunion>("modifierSession", { params: id(sid), body }),
};

export const parametresApi = {
  lire: () => callRoute<ParametresGeneraux>("parametres"),
  modifier: (p: ParametresGeneraux) => callRoute<ParametresGeneraux>("modifierParametres", { body: p }),
};

export const aidesApi = {
  types: () => callRoute<ParametresAide[]>("typesAide"),
  creer: (typeAide: string, montant: number) => callRoute<ParametresAide>("creerTypeAide", { body: { typeAide, montant } }),
  modifier: (aid: string, typeAide: string, montant: number) =>
    callRoute<ParametresAide>("modifierTypeAide", { params: id(aid), body: { id: aid, typeAide, montant } }),
  supprimer: (aid: string) => callRoute("supprimerTypeAide", { params: id(aid) }),
};

export const bilansApi = {
  global: () => callRoute<BilanGlobal>("bilanGlobal"),
  exercice: (eid: string) => callRoute<BilanResponse>("bilanExercice", { params: id(eid) }),
};

export const operationsApi = {
  journal: (filtres: { type?: string; sens?: string; exerciceId?: string; sessionId?: string } = {}) =>
    callRoute<OperationResponse[]>("operations", { query: filtres }),
  duMembre: (mid: string) => callRoute<OperationResponse[]>("operationsMembre", { params: membreId(mid) }),
  lire: (oid: string) => callRoute<OperationResponse>("operation", { params: id(oid) }),
  ecrituresFilles: (oid: string) => callRoute<OperationResponse[]>("ecrituresFilles", { params: id(oid) }),
};

export const renflouementsApi = {
  lister: (filtres: { exerciceId?: string; membreId?: string } = {}) => callRoute<Renflouement[]>("renflouements", { query: filtres }),
  simulation: () => callRoute<RenflouementCalcul>("simulationRenflouement"),
  recouvrerSurEpargne: (mid: string) => callRoute<RecouvrementResultat>("recouvrerSurEpargne", { params: id(mid) }),
};

export const depensesApi = {
  lister: (exerciceId?: string) => callRoute<Depense[]>("depenses", { query: { exerciceId } }),
  creer: (nature: NatureDepense, montant: number, libelle?: string) => callRoute<Depense>("creerDepense", { body: { nature, montant, libelle } }),
};

export const interetsApi = {
  etat: () => callRoute<InteretsEtat>("interets"),
  repartir: () => callRoute<RepartitionInteret>("repartirInterets"),
};

export const adhesionsApi = {
  soumettre: (body: DemandeAdhesionForm) => callRoute<DemandeAdhesion>("soumettreAdhesion", { body }),
  lister: (statut?: StatutAdhesion) => callRoute<DemandeAdhesion[]>("adhesions", { query: { statut } }),
  valider: (did: string) =>
    callRoute<{ success: boolean; message: string; demande: DemandeAdhesion; membre: Membre }>("validerAdhesion", { params: id(did) }),
  rejeter: (did: string, motif?: string) => callRoute<DemandeAdhesion>("rejeterAdhesion", { params: id(did), body: { motif } }),
};

/** Destinataire : le membre connecté et, pour un responsable, son poste. */
export interface Destinataire { membreId?: string; role?: string }
export const notificationsApi = {
  lister: (d: Destinataire) => callRoute<NotificationItem[]>("notifications", { query: { membreId: d.membreId, role: d.role } }),
  marquerLue: (nid: string) => callRoute("notificationLue", { params: id(nid) }),
  toutLu: (d: Destinataire) => callRoute("notificationsToutLu", { query: { membreId: d.membreId, role: d.role } }),
};

export const messagerieApi = {
  lister: () => callRoute<MessageBureau[]>("messagesBureau"),
  envoyer: (posteId: string, contenu: string) => callRoute<MessageBureau>("envoyerMessageBureau", { body: { posteId, contenu } }),
};

export const assistantApi = {
  etat: () => callRoute<AssistantEtat>("assistantEtat"),
  demander: (message: string, membreId?: string) => callRoute<AssistantReponse>("assistantMessage", { body: { message, membreId } }),
};

export const suiviAnnuelApi = {
  lire: (exerciceId: string, membreId?: string) => callRoute<SuiviAnnuel>("suiviAnnuel", { params: id(exerciceId), query: { membreId } }),
};
