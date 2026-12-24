import React, { useState } from "react";
import { StyleSheet, Text, View } from "react-native";
import { useQuery } from "@tanstack/react-query";
import {
  AmountText, AsyncContent, Badge, Banner, Button, DataTable, InfoBox, MemberCell, Panel, PanelHeading, ScreenHeader, Segmented,
} from "../../components/ui";
import { Page } from "../../components/layout/Page";
import { COLORS, TYPOGRAPHY } from "../../theme/tokens";
import { renflouementsApi, versementsApi } from "../../services/api";
import { useMembres, useOperation } from "../common";
import { AmountForm } from "./VersementsScreen";
import type { Membre, Renflouement } from "../../types";
import { STATUT_VERSEMENT_LABELS, amount, date, dateTime, fcfa, fullName } from "../../utils/format";

/**
 * Renflouement annuel (réunion §3.1–3.2) : calculé à la clôture de l'exercice.
 * Dépenses d'assistance → part solidarité ; agapé + prime du bureau + autres dépenses → part inscription ;
 * chaque total est divisé par le nombre de membres actifs (non désactivés). Le paiement est ventilé par le serveur
 * entre les deux caisses. Aucune pénalité de retard.
 */
export default function RenflouementScreen({ breadcrumb }: { breadcrumb: string[] }) {
  const simu = useQuery({ queryKey: ["renflouement", "simulation"], queryFn: renflouementsApi.simulation, retry: 0 });
  const list = useQuery({ queryKey: ["renflouements"], queryFn: () => renflouementsApi.lister() });
  const paiements = useQuery({ queryKey: ["versements", "renflouement"], queryFn: () => versementsApi.lister("renflouement") });
  const membres = useMembres();
  const [vue, setVue] = useState<"dus" | "tous">("dus");
  const [form, setForm] = useState(false);
  const op = useOperation();

  const all = (list.data ?? []).slice().sort((a, b) => (b.dateCalcul ?? "").localeCompare(a.dateCalcul ?? ""));
  const rows = vue === "dus" ? all.filter((r) => r.reste > 0) : all;
  const enAttente = (paiements.data ?? []).filter((v) => v.statut === "en_attente");
  const debiteurs = (membres.data ?? []).filter((m) => (m.detteSolidarite ?? 0) + (m.detteRenflouement ?? 0) > 0 && (m.epargne ?? 0) > 0);

  const recouvrer = (m: Membre) => op.ask({
    title: "Recouvrer sur l'épargne", destructive: true, confirmLabel: "Prélever",
    message: "Le montant dû (solidarité, puis renflouement) est prélevé sur l'épargne du membre, dans la limite de son épargne.",
    details: [{ label: "Membre", value: fullName(m) }, { label: "Dette", value: fcfa((m.detteSolidarite ?? 0) + (m.detteRenflouement ?? 0)) }, { label: "Épargne", value: fcfa(m.epargne) }],
    run: () => renflouementsApi.recouvrerSurEpargne(m.id), success: "Recouvrement effectué",
  });

  return (
    <Page>
      <ScreenHeader variant="stack" breadcrumb={breadcrumb} eyebrow="FIN D'EXERCICE" title="Renflouement"
        subtitle="Les dépenses de l'année sont réparties entre tous les membres actifs, à la clôture de l'exercice."
        actions={op.canWrite ? <Button title="Enregistrer un paiement" icon="plus" onPress={() => setForm(true)} /> : <Badge label="Lecture seule" tone="info" />} />

      <Banner icon="refresh-cw" eyebrow="Exercice en cours — aperçu de la clôture"
        title={simu.data ? `${fcfa(simu.data.partTotale)} par membre actif` : simu.isLoading ? "…" : "Aucun exercice en cours"}
        text={simu.data ? `Assistances ${fcfa(simu.data.totalAssistances)} → ${fcfa(simu.data.partSolidarite)} (solidarité) · Fonctionnement ${fcfa(simu.data.totalFonctionnement)} → ${fcfa(simu.data.partInscription)} (inscription) · ${simu.data.nbMembresAJour} membres actifs` : undefined} />
      <InfoBox style={{ marginTop: 16 }}>
        <Text style={styles.note}>Tous les membres actifs contribuent à parts égales, y compris ceux qui ont reçu une aide ou qui ont déjà une dette. Seuls les comptes désactivés sont exclus. Aucune pénalité n'est appliquée sur le renflouement : un membre en retard ne peut simplement pas recevoir d'aide.</Text>
      </InfoBox>

      <Panel style={{ marginTop: 16 }}>
        <PanelHeading title="Parts de renflouement" subtitle="Une ligne par membre et par exercice clôturé."
          right={<Segmented value={vue} onChange={(v) => setVue(v as "dus" | "tous")} options={[{ value: "dus", label: "Restant dû" }, { value: "tous", label: "Toutes" }]} />} />
        <AsyncContent isLoading={list.isLoading} error={list.error} onRetry={() => list.refetch()} isEmpty={rows.length === 0}
          emptyTitle={vue === "dus" ? "Aucun renflouement dû" : "Aucun renflouement calculé"}>
          <DataTable<Renflouement>
            rows={rows} keyOf={(r) => r.id}
            columns={[
              { key: "m", title: "Membre", flex: 2, render: (r) => <MemberCell first={r.membre?.prenom} last={r.membre?.nom} sub={`Calculé le ${date(r.dateCalcul)}`} id={r.membre?.id} /> },
              { key: "s", title: "Solidarité", flex: 1, align: "right", render: (r) => <AmountText text={`${amount(r.payeSolidarite)} / ${amount(r.partSolidarite)}`} /> },
              { key: "i", title: "Inscription", flex: 1, align: "right", render: (r) => <AmountText text={`${amount(r.payeInscription)} / ${amount(r.partInscription)}`} /> },
              { key: "r", title: "Reste", flex: 1, align: "right", render: (r) => <Badge label={r.reste > 0 ? fcfa(r.reste) : "Soldé"} tone={r.reste > 0 ? "warning" : "good"} /> },
            ]}
          />
        </AsyncContent>
      </Panel>

      <Panel style={{ marginTop: 16 }}>
        <PanelHeading title="Paiements à valider" subtitle="Les paiements sont validés dans « Versements » par le trésorier." />
        <AsyncContent isLoading={paiements.isLoading} error={paiements.error} onRetry={() => paiements.refetch()} isEmpty={enAttente.length === 0} emptyTitle="Aucun paiement en attente">
          <View style={styles.pad}>
            {enAttente.map((v) => (
              <View key={v.id} style={styles.line}>
                <Text style={styles.body}>{fullName(v.membre)} · {dateTime(v.dateVersement)}</Text>
                <View style={{ flexDirection: "row", gap: 8, alignItems: "center" }}>
                  <Text style={styles.strong}>{fcfa(v.montant)}</Text>
                  <Badge label={STATUT_VERSEMENT_LABELS[v.statut] ?? v.statut} tone="warning" />
                  {op.canWrite ? <Button title="Valider" icon="check" onPress={() => op.ask({ title: "Valider le versement", message: "Le paiement est ventilé : part assistances vers la caisse de solidarité, part fonctionnement vers la caisse d'inscription.", details: [{ label: "Membre", value: fullName(v.membre) }, { label: "Montant", value: fcfa(v.montant) }], run: () => versementsApi.accepter(v.id), success: "Paiement validé" })} /> : null}
                </View>
              </View>
            ))}
          </View>
        </AsyncContent>
      </Panel>

      <Panel style={{ marginTop: 16 }}>
        <PanelHeading title="Recouvrement sur l'épargne" subtitle="Membres non à jour qui ont une épargne." />
        <AsyncContent isLoading={membres.isLoading} error={membres.error} onRetry={() => membres.refetch()} isEmpty={debiteurs.length === 0} emptyTitle="Aucun membre concerné">
          <View style={styles.pad}>
            {debiteurs.map((m) => (
              <View key={m.id} style={styles.line}>
                <Text style={styles.body}>{fullName(m)}</Text>
                <View style={{ flexDirection: "row", gap: 8, alignItems: "center", flexWrap: "wrap" }}>
                  <Text style={styles.muted}>Dette {fcfa((m.detteSolidarite ?? 0) + (m.detteRenflouement ?? 0))} · Épargne {fcfa(m.epargne)}</Text>
                  {op.canWrite ? <Button title="Recouvrer" icon="download" variant="secondary" onPress={() => recouvrer(m)} /> : null}
                </View>
              </View>
            ))}
          </View>
        </AsyncContent>
      </Panel>

      {form ? (
        <AmountForm title="Paiement du renflouement" hint="Le montant ne peut pas dépasser le renflouement restant dû."
          onClose={() => setForm(false)}
          onSubmit={(mid, montant, nom) => {
            setForm(false);
            op.ask({ title: "Enregistrer le paiement", message: "Le paiement sera en attente de validation par le trésorier.",
              details: [{ label: "Membre", value: nom }, { label: "Montant", value: fcfa(montant) }],
              run: () => versementsApi.renflouement(mid, montant), success: "Paiement enregistré" });
          }} />
      ) : null}
      {op.element}
    </Page>
  );
}

const styles = StyleSheet.create({
  note: { ...TYPOGRAPHY.small, color: COLORS.primary },
  pad: { paddingHorizontal: 21, paddingBottom: 21, gap: 10 },
  line: { flexDirection: "row", justifyContent: "space-between", alignItems: "center", flexWrap: "wrap", gap: 8, paddingVertical: 6, borderBottomWidth: 1, borderBottomColor: COLORS.border },
  body: { ...TYPOGRAPHY.body, color: COLORS.foreground },
  strong: { ...TYPOGRAPHY.bodyMedium, color: COLORS.foreground },
  muted: { ...TYPOGRAPHY.small, color: COLORS.mutedForeground },
});
