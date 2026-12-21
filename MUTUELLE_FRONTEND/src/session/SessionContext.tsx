import React, { createContext, useCallback, useContext, useEffect, useMemo, useState } from "react";
import { useQueryClient } from "@tanstack/react-query";
import { authApi } from "../services/api";
import type { Membre, Poste } from "../types";
import { clearSession, loadSession, saveSession } from "./storage";
import { setCacheScope, viderCache } from "../offline/cache";

/**
 * Session de l'application.
 * Le backend connecté renvoie l'identité à la connexion ({success, message, data}) mais
 * n'émet pas encore de jeton signé : la session (identité + rôle) est conservée sur l'appareil
 * et effacée à la déconnexion. Le client API enverra « Authorization » dès qu'un jeton existera.
 *
 * Trois acteurs seulement : Secrétaire Générale (écriture), Président (lecture seule), Membre.
 */
export type Role = "SG" | "PR" | "MB";
export type Espace = "admin" | "dashboard" | "membre";
export type AccountKind = "administration" | "membre";

export interface SessionUser {
  /** Identifiant du poste (SG, PR) ou du membre (MB). */
  id: string;
  role: Role;
  login: string;
  displayName: string;
  firstName: string;
  /** Membre rattaché : le membre lui-même, ou l'occupant du poste. */
  membreId?: string;
}

export const ROLE_LABELS: Record<Role, string> = {
  SG: "Secrétaire générale",
  PR: "Président",
  MB: "Membre",
};

export const espaceFor = (role: Role): Espace => (role === "SG" ? "admin" : role === "PR" ? "dashboard" : "membre");

const POSTE_ROLES: Record<string, Role> = { SECRETAIRE_GENERAL: "SG", PRESIDENT: "PR" };

function fromPoste(p: Poste): SessionUser {
  const role = POSTE_ROLES[String(p.intitule)];
  if (!role) {
    throw { status: 403, data: { message: "Poste non pris en charge par cette application (Secrétaire générale ou Président uniquement)." } };
  }
  const m = p.membre;
  const nom = [m?.prenom, m?.nom].filter(Boolean).join(" ");
  return { id: p.id, role, login: p.login, displayName: nom || ROLE_LABELS[role], firstName: m?.prenom || ROLE_LABELS[role], membreId: m?.id };
}

function fromMembre(m: Membre): SessionUser {
  const nom = [m.prenom, m.nom].filter(Boolean).join(" ");
  return { id: m.id, role: "MB", login: m.couriel, displayName: nom || m.couriel, firstName: m.prenom || nom, membreId: m.id };
}

interface SessionValue {
  user: SessionUser | null;
  espace: Espace | null;
  isReadOnly: boolean;
  restoring: boolean;
  connecter: (login: string, motDePasse: string, kind: AccountKind) => Promise<void>;
  deconnecter: () => Promise<void>;
}

const Ctx = createContext<SessionValue | null>(null);

export const SessionProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const queryClient = useQueryClient();
  const [user, setUser] = useState<SessionUser | null>(null);
  const [restoring, setRestoring] = useState(true);

  useEffect(() => {
    loadSession()
      .then((raw) => {
        if (raw) {
          const u = JSON.parse(raw) as SessionUser;
          setCacheScope(u.id);
          setUser(u);
        }
      })
      .catch(() => {})
      .finally(() => setRestoring(false));
  }, []);

  const connecter = useCallback(async (login: string, motDePasse: string, kind: AccountKind) => {
    const res = kind === "administration"
      ? await authApi.loginAdministration(login, motDePasse)
      : await authApi.loginMembre(login, motDePasse);
    if (!res?.success || !res.data) {
      throw { status: 401, data: { message: res?.message || "Identifiant ou mot de passe incorrect." } };
    }
    const next = kind === "administration" ? fromPoste(res.data as Poste) : fromMembre(res.data as Membre);
    await saveSession(JSON.stringify(next));
    setCacheScope(next.id);
    queryClient.clear();
    setUser(next);
  }, [queryClient]);

  const deconnecter = useCallback(async () => {
    await viderCache(user?.id);
    setCacheScope(null);
    await clearSession();
    queryClient.clear();
    setUser(null);
  }, [queryClient, user]);

  const value = useMemo<SessionValue>(() => ({
    user,
    espace: user ? espaceFor(user.role) : null,
    isReadOnly: user?.role === "PR",
    restoring,
    connecter,
    deconnecter,
  }), [user, restoring, connecter, deconnecter]);

  return <Ctx.Provider value={value}>{children}</Ctx.Provider>;
};

export function useSession(): SessionValue {
  const v = useContext(Ctx);
  if (!v) throw new Error("useSession doit être utilisé sous <SessionProvider>.");
  return v;
}
