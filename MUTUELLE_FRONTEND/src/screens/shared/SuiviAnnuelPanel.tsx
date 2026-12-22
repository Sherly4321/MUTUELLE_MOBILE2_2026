import React, { useState } from "react";
import { StyleSheet, Text, View } from "react-native";
import { useQuery } from "@tanstack/react-query";
import { AsyncContent, DataTable, ExportButtons, KeyValue, Panel, PanelHeading, SearchField, Segmented } from "../../components/ui";
import { COLORS, TYPOGRAPHY } from "../../theme/tokens";
import { suiviAnnuelApi } from "../../services/api";
import type { SuiviLigne, SuiviPoste } from "../../types";
import { amount, date, fcfa, fullName } from "../../utils/format";

type Cle = "solidarite" | "renflouement";
/** Libellés sans « X » : plus parlants pour les membres (demande de Sherly). */
export const LIBELLES_SUIVI = {
  versePasse: "Versé l'exercice passé",
  dettePassee: "Dette de l'exercice passé",
  verseActuel: "Versé cet exercice",
  detteActuelle: "Dette de l'exercice actuel",
  formule: "Formule de la réunion",
} as const;
const NOTE = "Dette de l'exercice actuel : reste dû enregistré. La formule dictée en réunion — (versé l'exercice passé + versé cet exercice) − dette de l'exercice passé — est affichée à titre indicatif : son sens reste à valider avec l'enseignante.";

/**
 * Suivi annuel individuel (réunion §3.3) : versé et dette de l'exercice passé, versé et dette de l'exercice actuel,
 * pour la solidarité et le renflouement. Bureau : tous les membres ; membre : sa seule ligne.
 */
export const SuiviAnnuelPanel: React.FC<{ exerciceId?: string; membreId?: string; style?: object }> = ({ exerciceId, membreId, style }) => {
  const q = useQuery({
    queryKey: ["suivi-annuel", exerciceId, membreId],
    queryFn: () => suiviAnnuelApi.lire(exerciceId!, membreId),
    enabled: !!exerciceId, retry: 0,
  });
  const [poste, setPoste] = useState<Cle>("solidarite");
  const [recherche, setRecherche] = useState("");
  const d = q.data;
  const sous = d ? `Exercice actuel ouvert le ${date(d.dateOuverture)}${d.dateOuverturePrecedent ? ` · exercice passé ouvert le ${date(d.dateOuverturePrecedent)}` : " · aucun exercice passé"}` : "";

  if (membreId) {
    const l = d?.lignes[0];
    return (
      <Panel style={style}>
        <PanelHeading title="Mon suivi annuel" subtitle={sous} />
        <AsyncContent isLoading={q.isLoading && !!exerciceId} error={q.error} onRetry={() => q.refetch()} isEmpty={!l} emptyTitle="Aucun exercice en cours">
          {l ? (
            <View style={styles.pad}>
              {(["solidarite", "renflouement"] as Cle[]).map((k) => <Bloc key={k} titre={k === "solidarite" ? "Solidarité" : "Renflouement"} p={l[k]} />)}
            </View>
          ) : null}
        </AsyncContent>
      </Panel>
    );
  }

  const rows = (d?.lignes ?? []).filter((l) => fullName(l).toLocaleLowerCase("fr").includes(recherche.toLocaleLowerCase("fr")));
  const col = (title: string, f: (p: SuiviPoste) => number, strong = false) => ({
    key: title, title, flex: 1, align: "right" as const,
    render: (l: SuiviLigne) => <Text style={[TYPOGRAPHY.small, { color: COLORS.foreground }, strong && { fontWeight: "600" as const }]}>{amount(f(l[poste]))}</Text>,
  });
  return (
    <Panel style={style}>
      <PanelHeading title="Suivi annuel solidarité et renflouement" subtitle={sous}
        right={exerciceId ? <ExportButtons type="suivi-annuel" params={{ exerciceId }} /> : undefined} />
      <View style={styles.filters}>
        <Segmented value={poste} onChange={(v) => setPoste(v as Cle)} options={[{ value: "solidarite", label: "Solidarité" }, { value: "renflouement", label: "Renflouement" }]} />
        <SearchField value={recherche} onChange={setRecherche} placeholder="Rechercher un membre…" />
      </View>
      <AsyncContent isLoading={q.isLoading && !!exerciceId} error={q.error} onRetry={() => q.refetch()} isEmpty={rows.length === 0}
        emptyTitle={exerciceId ? "Aucun membre" : "Choisissez un exercice"}>
        <DataTable<SuiviLigne>
          rows={rows} keyOf={(l) => l.membreId}
          columns={[
            { key: "n", title: "Membre", flex: 1.8, render: (l) => fullName(l) },
            col(LIBELLES_SUIVI.versePasse, (p) => p.etatPrecedent),
            col(LIBELLES_SUIVI.dettePassee, (p) => p.dettePrecedente),
            col(LIBELLES_SUIVI.verseActuel, (p) => p.verse),
            col(LIBELLES_SUIVI.detteActuelle, (p) => p.dette, true),
            col(LIBELLES_SUIVI.formule, (p) => p.formuleReunion),
          ]}
        />
      </AsyncContent>
      <Text style={[styles.note, styles.pad]}>{NOTE}</Text>
    </Panel>
  );
};

const Bloc: React.FC<{ titre: string; p: SuiviPoste }> = ({ titre, p }) => (
  <View style={{ marginBottom: 10 }}>
    <Text style={[TYPOGRAPHY.h3, { color: COLORS.foreground, marginBottom: 4 }]}>{titre}</Text>
    <KeyValue label={LIBELLES_SUIVI.versePasse} value={fcfa(p.etatPrecedent)} />
    <KeyValue label={LIBELLES_SUIVI.dettePassee} value={fcfa(p.dettePrecedente)} />
    <KeyValue label={LIBELLES_SUIVI.verseActuel} value={fcfa(p.verse)} />
    <KeyValue label={LIBELLES_SUIVI.detteActuelle} value={fcfa(p.dette)} strong />
  </View>
);

const styles = StyleSheet.create({
  pad: { paddingHorizontal: 21, paddingBottom: 16 },
  filters: { paddingHorizontal: 14, paddingBottom: 10, gap: 10 },
  note: { ...TYPOGRAPHY.small, color: COLORS.mutedForeground, marginTop: 4 },
});
