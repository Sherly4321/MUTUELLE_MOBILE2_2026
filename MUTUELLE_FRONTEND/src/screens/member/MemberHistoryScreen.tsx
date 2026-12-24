import React, { useState } from "react";
import { View } from "react-native";
import { useQuery } from "@tanstack/react-query";
import { AsyncContent, ExportButtons, Panel, PanelHeading, ScreenHeader, Select } from "../../components/ui";
import { Page } from "../../components/layout/Page";
import { exercicesApi, operationsApi } from "../../services/api";
import { useSession } from "../../session/SessionContext";
import { OperationsTable } from "../shared/OperationsTable";
import { date } from "../../utils/format";

/** Historique du membre : GET /api/operations/membre/{id}, filtrable par exercice (lot 11). */
export default function MemberHistoryScreen() {
  const { user } = useSession();
  const id = user?.membreId ?? "";
  const [exerciceId, setExerciceId] = useState("");
  const q = useQuery({ queryKey: ["operations", "membre", id], queryFn: () => operationsApi.duMembre(id), enabled: !!id });
  const exercices = useQuery({ queryKey: ["exercices"], queryFn: exercicesApi.lister, retry: 0 });
  const rows = (q.data ?? []).filter((o) => !exerciceId || o.exerciceId === exerciceId)
    .sort((a, b) => (b.dateOperation ?? "").localeCompare(a.dateOperation ?? ""));
  const listeEx = (exercices.data ?? []).slice().sort((a, b) => (b.dateOuverture ?? "").localeCompare(a.dateOuverture ?? ""));
  return (
    <Page>
      <ScreenHeader breadcrumb={["Espace membre", "Historique"]} eyebrow="MES OPÉRATIONS" title="Mon historique" subtitle="Toutes vos opérations validées par la mutuelle, exercice par exercice." />
      <Panel>
        <PanelHeading title="Opérations" subtitle={`${rows.length} écriture(s)`}
          right={<ExportButtons type="releve" label="Télécharger mon relevé" params={{ membreId: id }} />} />
        {listeEx.length > 0 ? (
          <View style={{ paddingHorizontal: 14, paddingBottom: 10 }}>
            <Select label="Exercice" value={exerciceId} onChange={setExerciceId} placeholder="Tous les exercices"
              options={[{ value: "", label: "Tous les exercices" }, ...listeEx.map((e) => ({ value: e.id, label: `Du ${date(e.dateOuverture)} au ${date(e.dateFinPrevue ?? e.dateFermeture)}` }))]} />
          </View>
        ) : null}
        <AsyncContent isLoading={q.isLoading} error={q.error} onRetry={() => q.refetch()} isEmpty={rows.length === 0}
          emptyTitle="Aucune opération pour le moment" emptyMessage="Vos dépôts, cotisations et remboursements validés apparaîtront ici.">
          <OperationsTable rows={rows} showMember={false} allowDetail={false} />
        </AsyncContent>
      </Panel>
    </Page>
  );
}
