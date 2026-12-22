import React, { useState } from "react";
import { StyleSheet, View } from "react-native";
import { useQuery } from "@tanstack/react-query";
import { AsyncContent, ExportButtons, Panel, PanelHeading, ScreenHeader, Segmented, Select } from "../../components/ui";
import { Page } from "../../components/layout/Page";
import { exercicesApi, operationsApi, sessionsApi } from "../../services/api";
import { OperationsTable } from "../shared/OperationsTable";
import { SessionsPanel } from "../shared/SessionsPanel";
import { date, dateTime } from "../../utils/format";

/**
 * Historique (L16, lot 11) : journal des opérations filtré par exercice, par session et par sens
 * (GET /api/operations?exerciceId=&sessionId=&sens=), et historique des exercices et de leurs sessions.
 */
export default function HistoriqueScreen({ breadcrumb }: { breadcrumb: string[] }) {
  const [vue, setVue] = useState<"operations" | "exercices">("operations");
  const [sens, setSens] = useState("");
  const [exerciceId, setExerciceId] = useState("");
  const [sessionId, setSessionId] = useState("");
  const exercices = useQuery({ queryKey: ["exercices"], queryFn: exercicesApi.lister });
  const sessions = useQuery({ queryKey: ["sessions", exerciceId], queryFn: () => sessionsApi.lister(exerciceId), enabled: !!exerciceId });
  const filtres = { sens: sens || undefined, exerciceId: exerciceId || undefined, sessionId: sessionId || undefined };
  const q = useQuery({ queryKey: ["operations", "journal", filtres], queryFn: () => operationsApi.journal(filtres), enabled: vue === "operations" });
  const rows = (q.data ?? []).slice().sort((a, b) => (b.dateOperation ?? "").localeCompare(a.dateOperation ?? ""));
  const listeEx = (exercices.data ?? []).slice().sort((a, b) => (b.dateOuverture ?? "").localeCompare(a.dateOuverture ?? ""));

  return (
    <Page>
      <ScreenHeader variant="stack" breadcrumb={breadcrumb} eyebrow="TRAÇABILITÉ" title="Historique"
        subtitle="Tout ce qui s'est passé dans la mutuelle : opérations, exercices et sessions."
        actions={<Segmented value={vue} onChange={(v) => setVue(v as "operations" | "exercices")}
          options={[{ value: "operations", label: "Opérations" }, { value: "exercices", label: "Exercices et sessions" }]} />} />
      {vue === "operations" ? (
        <Panel>
          <PanelHeading title="Journal des opérations" subtitle={`${rows.length} écriture(s)`}
            right={<Segmented value={sens} onChange={setSens} options={[{ value: "", label: "Toutes" }, { value: "ENTREE", label: "Entrées" }, { value: "SORTIE", label: "Sorties" }]} />} />
          <View style={styles.filters}>
            <View style={styles.filter}>
              <Select label="Exercice" value={exerciceId} onChange={(v) => { setExerciceId(v); setSessionId(""); }} placeholder="Tous les exercices"
                options={[{ value: "", label: "Tous les exercices" }, ...listeEx.map((e) => ({ value: e.id, label: `Du ${date(e.dateOuverture)} au ${date(e.dateFinPrevue ?? e.dateFermeture)}` }))]} />
            </View>
            <View style={styles.filter}>
              <Select label="Session" value={sessionId} onChange={setSessionId} placeholder={exerciceId ? "Toutes les sessions" : "Choisissez d'abord un exercice"}
                options={[{ value: "", label: "Toutes les sessions" }, ...(sessions.data ?? []).map((s) => ({ value: s.id, label: `N° ${s.numero} · ${dateTime(s.dateSession)}` }))]} />
            </View>
          </View>
          <View style={{ paddingHorizontal: 14, paddingBottom: 10 }}>
            <ExportButtons type="historique" label="Télécharger ce journal :" params={filtres} />
          </View>
          <AsyncContent isLoading={q.isLoading} error={q.error} onRetry={() => q.refetch()} isEmpty={rows.length === 0}
            emptyTitle="Aucune opération" emptyMessage="Aucune écriture ne correspond à ces filtres.">
            <View><OperationsTable rows={rows} /></View>
          </AsyncContent>
        </Panel>
      ) : (
        <View style={{ gap: 16 }}>
          {listeEx.length === 0 ? <Panel><PanelHeading title="Aucun exercice" subtitle="Les exercices apparaîtront ici." /></Panel> : null}
          {listeEx.map((e) => (
            <View key={e.id}>
              <PanelHeading title={`Exercice du ${date(e.dateOuverture)} au ${date(e.dateFinPrevue)}`}
                subtitle={e.statut === "en cours" ? "En cours" : `Clôturé le ${date(e.dateFermeture)}`} />
              <SessionsPanel exerciceId={e.id} modifiable={false} onPick={(s) => { setVue("operations"); setExerciceId(e.id); setSessionId(s.id); }} />
            </View>
          ))}
        </View>
      )}
    </Page>
  );
}

const styles = StyleSheet.create({
  filters: { flexDirection: "row", flexWrap: "wrap", gap: 12, paddingHorizontal: 14, paddingBottom: 10 },
  filter: { flexGrow: 1, minWidth: 220 },
});
