import type { IconName } from "../components/ui/Icon";
import type { Espace } from "../session/SessionContext";
import type { NavKey } from "./types";

export interface MenuEntry { key: NavKey; label: string; icon: IconName }

/** Entrées des trois espaces (spécification : barre latérale + onglets). */
export const MENU: Record<Espace, MenuEntry[]> = {
  admin: [
    { key: "Accueil", label: "Accueil", icon: "home" },
    { key: "Hub", label: "Gestion", icon: "grid" },
    { key: "Assistant", label: "Assistant", icon: "message-circle" },
    { key: "Profil", label: "Profil", icon: "user" },
  ],
  dashboard: [
    { key: "Accueil", label: "Tableau de bord", icon: "layout" },
    { key: "Hub", label: "Consultation", icon: "eye" },
    { key: "Assistant", label: "Assistant", icon: "message-circle" },
    { key: "Profil", label: "Profil", icon: "user" },
  ],
  membre: [
    { key: "Accueil", label: "Accueil", icon: "home" },
    { key: "Demandes", label: "Mes demandes", icon: "send" },
    { key: "Historique", label: "Historique", icon: "clock" },
    { key: "Assistant", label: "Assistant", icon: "message-circle" },
    { key: "Profil", label: "Profil", icon: "user" },
  ],
};

export const ESPACE_LABELS: Record<Espace, string> = {
  admin: "ESPACE ADMINISTRATION",
  dashboard: "TABLEAU DE BORD · LECTURE SEULE",
  membre: "ESPACE MEMBRE",
};
