import React from "react";
import { NativeStackScreenProps } from "@react-navigation/native-stack";
import { getFeature, isFeatureServed } from "../../navigation/featureRegistry";
import { useSession } from "../../session/SessionContext";
import type { AppStackParamList } from "../../navigation/types";
import PendingFeatureScreen from "./PendingFeatureScreen";
import MembresScreen from "../admin/MembresScreen";
import VersementsScreen from "../admin/VersementsScreen";
import PretsScreen from "../admin/PretsScreen";
import RemboursementsScreen from "../admin/RemboursementsScreen";
import AssistanceScreen from "../admin/AssistanceScreen";
import SessionsScreen from "../admin/SessionsScreen";
import ExercicesScreen from "../admin/ExercicesScreen";
import ParametresScreen from "../admin/ParametresScreen";
import BilansScreen from "../admin/BilansScreen";
import HistoriqueScreen from "../admin/HistoriqueScreen";
import RenflouementScreen from "../admin/RenflouementScreen";
import DepensesScreen from "../admin/DepensesScreen";
import AdhesionsScreen from "../admin/AdhesionsScreen";
import MessagerieScreen from "../admin/MessagerieScreen";

/** Aiguillage du hub : chaque fonction ouvre son écran ; une fonction non servie ouvre son écran d'attente. */
export default function FeatureScreen({ route }: NativeStackScreenProps<AppStackParamList, "Feature">) {
  const feature = getFeature(route.params.key);
  const { isReadOnly } = useSession();
  const breadcrumb = [isReadOnly ? "Consultation" : "Gestion", feature.label];
  if (!isFeatureServed(feature)) return <PendingFeatureScreen feature={feature} breadcrumb={breadcrumb} />;
  switch (feature.key) {
    case "membres": return <MembresScreen breadcrumb={breadcrumb} />;
    case "adhesions": return <AdhesionsScreen breadcrumb={breadcrumb} />;
    case "messagerie": return <MessagerieScreen breadcrumb={breadcrumb} />;
    case "inscriptions": return <VersementsScreen raison="inscription" breadcrumb={breadcrumb} />;
    case "solidarite": return <VersementsScreen raison="solidarite" breadcrumb={breadcrumb} />;
    case "epargne": return <VersementsScreen raison="epargne" breadcrumb={breadcrumb} />;
    case "prets": return <PretsScreen breadcrumb={breadcrumb} />;
    case "remboursements": return <RemboursementsScreen breadcrumb={breadcrumb} />;
    case "assistance": return <AssistanceScreen breadcrumb={breadcrumb} />;
    case "exercices": return <ExercicesScreen breadcrumb={breadcrumb} />;
    case "sessions": return <SessionsScreen breadcrumb={breadcrumb} />;
    case "parametres": return <ParametresScreen breadcrumb={breadcrumb} />;
    case "bilans": return <BilansScreen breadcrumb={breadcrumb} />;
    case "historique": return <HistoriqueScreen breadcrumb={breadcrumb} />;
    case "renflouement": return <RenflouementScreen breadcrumb={breadcrumb} />;
    case "depenses": return <DepensesScreen breadcrumb={breadcrumb} />;
    default: return <PendingFeatureScreen feature={feature} breadcrumb={breadcrumb} />;
  }
}
