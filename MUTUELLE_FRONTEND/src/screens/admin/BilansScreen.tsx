import React, { useState } from "react";
import { StyleSheet, Text, View } from "react-native";
import { useQuery } from "@tanstack/react-query";
import { AsyncContent, Badge, Banner, DataTable, ExportButtons, KeyValue, Option, Panel, PanelHeading, ScreenHeader, Select } from "../../components/ui";
import { Page } from "../../components/layout/Page";
import { COLORS, TYPOGRAPHY } from "../../theme/tokens";
import { useResponsive } from "../../theme/useResponsive";
import { bilansApi, exercicesApi } from "../../services/api";
import { SuiviAnnuelPanel } from "../shared/SuiviAnnuelPanel";
import { useServerError } from "../../components/ui";
import type { BilanResponse } from "../../types";
import { amount, date, dateTime, fcfa, humanize } from "../../utils/format";

/**
 * Rapports financiers (L12) : GET /api/bilan/global, GET /api/bilan/exercice/{id}
 * et deux PDF produits par le serveur : bilan des membres et bilan des caisses (GET /api/documents/{type}).
 * Tous les totaux sont calculés par le serveur ; l'écran ne fait qu'afficher.
 */
export default function BilansScreen({ breadcrumb }: { breadcrumb: string[] }) {
  const exercices = useQuery({ queryKey: ["exercices"], queryFn: exercicesApi.lister });
  const [portee, setPortee] = useState("global");
  const { showError, errorElement } = useServerError();
  const bilan = useQuery({
    queryKey: ["bilan", portee],
    queryFn: (): Promise<BilanResponse> => (portee === "global" ? bilansApi.global() : bilansApi.exercice(portee)),
  });
  const { twoColumns } = useResponsive();
  const options: Option[] = [{ value: "global", label: "Bilan global" },
    ...(exercices.data ?? []).map((e) => ({ value: e.id, label: `Exercice du ${date(e.dateOuverture)}`, sub: e.statut }))];
  const b = bilan.data;
  return (
    <Page>
      <ScreenHeader variant="stack" breadcrumb={breadcrumb} eyebrow="RAPPORTS FINANCIERS" title="Bilans"
        subtitle="Consultez les bilans de votre mutuelle en toute transparence."
        actions={
          <View style={{ flexDirection: "row", gap: 8, flexWrap: "wrap" }}>
            <ExportButtons type="bilan-membres" label="Télécharger le bilan membres" params={portee === "global" ? {} : { exerciceId: portee }} />
            <ExportButtons type="bilan-caisses" label="Télécharger le bilan caisses" params={portee === "global" ? { portee: "global", id: "global" } : { portee: "exercice", id: portee }} />
          </View>} />
      <View style={{ maxWidth: 420, marginBottom: 16 }}><Select label="Portée" value={portee} onChange={setPortee} options={options} /></View>
      <AsyncContent isLoading={bilan.isLoading} error={bilan.error} onRetry={() => bilan.refetch()} isEmpty={!b} loadingLabel="Calcul du bilan…">
        {b ? (
          <>
            <Banner icon="book-open" eyebrow={b.porteeLibelle || (b.portee === "global" ? "Bilan global" : "Bilan d'exercice")} title={`Résultat : ${fcfa(b.resultat)}`}
              text={`Entrées ${fcfa(b.totalEntrees)} · Sorties ${fcfa(b.totalSorties)} · calculé le ${dateTime(b.calculeLe)}`} />
            <View style={[styles.grid, !twoColumns && { flexDirection: "column" }]}>
              {b.caisses ? <Panel style={twoColumns ? styles.half : undefined}>
                <PanelHeading title="Caisses" subtitle="Soldes par caisse." />
                <View style={styles.pad}>
                  <KeyValue label="Épargne" value={fcfa(b.caisses.epargne)} />
                  <KeyValue label="Solidarité" value={fcfa(b.caisses.solidarite)} />
                  <KeyValue label="Inscription" value={fcfa(b.caisses.inscription)} />
                  <KeyValue label="Total" value={fcfa(b.caisses.total)} strong />
                </View>
              </Panel> : null}
              {b.tresor && b.pretsEnCours ? <Panel style={twoColumns ? styles.half : undefined}>
                <PanelHeading title="Trésor et engagements" subtitle="Épargne, intérêts et prêts." />
                <View style={styles.pad}>
                  <KeyValue label="Total des épargnes" value={fcfa(b.tresor.totalEpargnes)} />
                  <KeyValue label="Total des intérêts" value={fcfa(b.tresor.totalInterets)} />
                  <KeyValue label="Prêts en cours" value={`${amount(b.pretsEnCours.nombre)} · reste dû ${fcfa(b.pretsEnCours.resteDu)}`} />
                </View>
              </Panel> : null}
              {b.dettes ? <Panel style={twoColumns ? styles.half : undefined}>
                <PanelHeading title="Dettes des membres" />
                <View style={styles.pad}>
                  <KeyValue label="Inscription" value={fcfa(b.dettes.detteInscription)} />
                  <KeyValue label="Solidarité" value={fcfa(b.dettes.detteSolidarite)} />
                  <KeyValue label="Renflouement" value={fcfa(b.dettes.detteRenflouement)} />
                  <KeyValue label="Emprunts" value={fcfa(b.dettes.detteEmprunt)} />
                  <KeyValue label="Total" value={fcfa(b.dettes.total)} strong />
                </View>
              </Panel> : null}
              {b.effectifs ? <Panel style={twoColumns ? styles.half : undefined}>
                <PanelHeading title="Effectifs" />
                <View style={styles.pad}>
                  <KeyValue label="Membres" value={amount(b.effectifs.total)} strong />
                  <KeyValue label="Actifs" value={amount(b.effectifs.actifs)} />
                  <KeyValue label="Inactifs" value={amount(b.effectifs.inactifs)} />
                </View>
              </Panel> : null}
            </View>
            <Panel style={{ marginTop: 16 }}>
              <PanelHeading title="Opérations par nature" subtitle="Totaux par type d'opération." />
              {b.natures.length === 0 ? <Text style={[styles.muted, { padding: 21 }]}>Aucune opération sur la période.</Text> : (
                <DataTable rows={b.natures} keyOf={(n) => `${n.type}-${n.sens}`} columns={[
                  { key: "t", title: "Nature", flex: 2, render: (n) => humanize(n.type) },
                  { key: "s", title: "Sens", flex: 1, render: (n) => <Badge label={n.sens === "ENTREE" ? "Entrée" : "Sortie"} tone={n.sens === "ENTREE" ? "good" : "warning"} /> },
                  { key: "n", title: "Nombre", flex: 0.8, align: "right", render: (n) => amount(n.nombre) },
                  { key: "m", title: "Montant", flex: 1.2, align: "right", render: (n) => fcfa(n.montant) },
                ]} />
              )}
            </Panel>
          </>
        ) : null}
      </AsyncContent>
      <SuiviAnnuelPanel style={{ marginTop: 16 }}
        exerciceId={portee !== "global" ? portee : (exercices.data ?? []).find((e) => e.statut === "en cours")?.id ?? exercices.data?.[0]?.id} />
      {errorElement}
    </Page>
  );
}

const styles = StyleSheet.create({
  grid: { flexDirection: "row", flexWrap: "wrap", gap: 16, marginTop: 16 },
  half: { width: "48.8%" },
  pad: { paddingHorizontal: 21, paddingBottom: 14 },
  muted: { ...TYPOGRAPHY.small, color: COLORS.mutedForeground },
});
