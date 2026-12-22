/**
 * Classification UNIQUE des erreurs pour l'affichage (fiche 1, tâche 6).
 *
 * Quatre catégories, affichées par components/ui/ServerErrorView :
 *  - invalid   : entrée invalide (400 avec erreurs de champ / `details`)
 *  - business  : refus métier (409, 422, `success:false`, 404, route non publiée)
 *  - forbidden : droit insuffisant (401, 403, écriture tentée en lecture seule)
 *  - outage    : panne. Trois cas distincts à l'écran : réseau coupé, délai dépassé (serveur
 *                qui se réveille) et erreur interne du serveur (5xx, le serveur a bien répondu).
 *
 * Lit le format d'erreur cible du contrat (§5 : code, message, details, horodatage)
 * ainsi que la forme actuelle du backend ({ success: false, message }).
 * Présentation uniquement : aucune règle métier ici.
 */
import { RouteNotPublishedError } from "../api/client";

export type ServerErrorKind = "invalid" | "business" | "forbidden" | "outage";

export interface ClassifiedError {
  kind: ServerErrorKind;
  status?: number;
  code?: string;
  title: string;
  message: string;
  fieldErrors: string[];
  retryable: boolean;
}

export const ERROR_TITLES: Record<ServerErrorKind, string> = {
  invalid: "Entrée invalide",
  business: "Opération refusée",
  forbidden: "Droit insuffisant",
  outage: "Service injoignable",
};

const DEFAULT_MESSAGES: Record<ServerErrorKind, string> = {
  invalid: "Certaines informations saisies ne sont pas valides.",
  business: "L'opération a été refusée.",
  forbidden: "Votre rôle ne permet pas cette action.",
  outage: "Impossible de joindre la mutuelle : le serveur est peut-être en train de redémarrer, ou la connexion Internet est coupée. Réessayez dans un instant.",
};

/** Mots qui trahissent un message technique : on ne les montre jamais à l'utilisateur. */
const TECHNICAL_WORDS = [
  "exception", "stacktrace", "nullpointer", "sql", "jdbc", "hibernate", "constraint",
  "java.", "org.", "com.", "undefined", "typeerror", "syntaxerror", "axios", "status code",
];

function cleanMessage(raw: unknown, kind: ServerErrorKind): string {
  if (typeof raw !== "string") return DEFAULT_MESSAGES[kind];
  const text = raw.trim();
  if (text.length < 3 || text.length > 200) return DEFAULT_MESSAGES[kind];
  const lower = text.toLowerCase();
  if (TECHNICAL_WORDS.some((w) => lower.includes(w))) return DEFAULT_MESSAGES[kind];
  return text;
}

function toFieldErrors(raw: unknown): string[] {
  if (!raw) return [];
  if (Array.isArray(raw)) {
    return raw
      .map((e: any) =>
        typeof e === "string" ? e : e?.message || e?.defaultMessage || (e?.champ || e?.field ? `${e.champ ?? e.field} invalide` : null)
      )
      .filter((x): x is string => typeof x === "string");
  }
  if (typeof raw === "object") {
    return Object.entries(raw as Record<string, unknown>).map(
      ([field, msg]) => `${field} : ${Array.isArray(msg) ? msg.join(", ") : String(msg)}`
    );
  }
  return typeof raw === "string" ? [raw] : [];
}

function build(kind: ServerErrorKind, message: string, extra: Partial<ClassifiedError> = {}): ClassifiedError {
  return {
    kind,
    title: ERROR_TITLES[kind],
    message,
    fieldErrors: [],
    retryable: kind === "outage",
    ...extra,
  };
}

/** Écriture tentée par un rôle en lecture seule. */
export const readOnlyError = (roleLabel?: string): ClassifiedError =>
  build(
    "forbidden",
    roleLabel
      ? `Le rôle « ${roleLabel} » consulte cet espace en lecture seule. Seule la Secrétaire Générale peut enregistrer des opérations.`
      : "Cet espace est en lecture seule pour votre rôle."
  );

/** Saisie refusée côté interface (formulaire incomplet, format). */
export const invalidInputError = (message: string, fieldErrors: string[] = []): ClassifiedError =>
  build("invalid", message, { fieldErrors });

/** Refus d'une pré-condition affichée par l'interface (la règle reste côté serveur). */
export const businessError = (message: string): ClassifiedError => build("business", message);

export function classifyServerError(error: unknown): ClassifiedError {
  const err: any = error ?? {};

  if (err && typeof err === "object" && "kind" in err && "fieldErrors" in err) {
    return err as ClassifiedError;
  }
  if (error instanceof RouteNotPublishedError) {
    return build("business", "Cette fonction sera bientôt disponible.", { title: "En attente de contrat" });
  }

  const status: number | undefined = err.status;
  const data: any = err.data;
  const code: string | undefined = typeof data?.code === "string" ? data.code : undefined;
  const rawMessage = data?.message ?? (typeof data === "string" ? data : undefined);

  if (status !== undefined && status >= 500) {
    return build("outage", "L'opération n'a pas pu aboutir. Réessayez ; si le problème continue, prévenez l'administrateur.",
      { status, title: "Une erreur est survenue" });
  }
  if (err.timeout) {
    return build("outage", "Le service démarre peut-être (jusqu'à une minute). Patientez puis réessayez.", { title: "Réponse trop lente" });
  }
  if (err.network) {
    return build("outage", "Impossible de joindre la mutuelle : le serveur est peut-être en train de redémarrer, ou la connexion Internet est coupée. Réessayez dans un instant.", { title: "Serveur injoignable" });
  }
  if (status === 401 || status === 403) {
    return build("forbidden", cleanMessage(rawMessage, "forbidden"), { status, code });
  }
  const fieldErrors = toFieldErrors(data?.details ?? data?.errors);
  if (status === 400 && (fieldErrors.length > 0 || data?.error === "Bad Request")) {
    return build("invalid", cleanMessage(rawMessage, "invalid"), { status, code, fieldErrors });
  }
  if (status === 400 || status === 404 || status === 409 || status === 422 || data?.success === false) {
    return build("business", cleanMessage(rawMessage, "business"), { status, code, fieldErrors });
  }
  // Erreur JavaScript levée côté client
  return build("business", cleanMessage(err.message, "business"), { status });
}
