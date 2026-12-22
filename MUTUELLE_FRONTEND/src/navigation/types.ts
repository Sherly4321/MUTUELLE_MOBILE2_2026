import type { FeatureKey } from "./featureRegistry";

/** Une seule pile ; chaque écran est enveloppé dans la coque Workspace. */
export type AppStackParamList = {
  Accueil: undefined;
  Hub: undefined;
  Historique: undefined;
  Demandes: undefined;
  Assistant: undefined;
  Profil: undefined;
  Feature: { key: FeatureKey };
};

export type AuthStackParamList = { Login: undefined; Adhesion: undefined };

export type NavKey = Exclude<keyof AppStackParamList, "Feature">;
