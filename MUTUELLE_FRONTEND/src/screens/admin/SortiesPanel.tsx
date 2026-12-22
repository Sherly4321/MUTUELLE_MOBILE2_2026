import React, { useState } from "react";
import { StyleSheet, Text, View } from "react-native";
import { useQuery } from "@tanstack/react-query";
import { AmountText, AsyncContent, Badge, BadgeTone, Button, DataTable, KeyValue, MemberCell, Modal, Panel, PanelHeading, Segmented } from "../../components/ui";
import { COLORS, TYPOGRAPHY } from "../../theme/tokens";
import { sortiesApi } from "../../services/api";
import { useOperation } from "../common";
import type { Sortie } from "../../types";
import { STATUT_SORTIE_LABELS, amount, dateTime, fcfa, fullName, raisonSortieLabel } from "../../utils/format";

export const toneForSortie = (s: string): BadgeTone =>
  s.startsWith("en_attente") ? "warning" : s === "accepte_par_sg_accepte_par_tr" ? "good" : "inactive";

/**
 * Demandes de sortie (prêts, retraits, aides) et leurs décisions — GET /api/sorties ;
 * POST /api/sorties/{id}/accepter-sg|refuser-sg (1re validation), accepter-tr|refuser-tr (2e validation),
 * confirmer-membre. Le contrat ramène toutes ces étapes à la Secrétaire générale.
 */
export const SortiesPanel: React.FC<{ title: string; subtitle: string; filter: (s: Sortie) => boolean }> = ({ title, subtitle, filter }) => {
  const q = useQuery({ queryKey: ["sorties"], queryFn: sortiesApi.lister });
  const [vue, setVue] = useState<"attente" | "toutes">("attente");
  const [sel, setSel] = useState<Sortie | null>(null);
  const op = useOperation();
  const all = (q.data ?? []).filter(filter).sort((a, b) => (b.dateSortie ?? "").localeCompare(a.dateSortie ?? ""));
  const rows = vue === "attente" ? all.filter((s) => s.statut.startsWith("en_attente")) : all;

  const decide = (s: Sortie, action: "acc1" | "ref1" | "acc2" | "ref2" | "conf") => {
    setSel(null);
    const map = {
      acc1: { t: "Valider la demande (1re validation)", run: () => sortiesApi.accepterPremierNiveau(s.id), ok: "Demande validée (1re étape)", d: false },
      ref1: { t: "Refuser la demande", run: () => sortiesApi.refuserPremierNiveau(s.id), ok: "Demande refusée", d: true },
      acc2: { t: "Valider définitivement (2e validation)", run: () => sortiesApi.accepterSecondNiveau(s.id), ok: "Demande validée", d: false },
      ref2: { t: "Refuser définitivement", run: () => sortiesApi.refuserSecondNiveau(s.id), ok: "Demande refusée", d: true },
      conf: { t: "Confirmer la remise au membre", run: () => sortiesApi.confirmerMembre(s.id), ok: "Remise confirmée", d: false },
    }[action];
    op.ask({ title: map.t, destructive: map.d, run: map.run, success: map.ok,
      details: [{ label: "Membre", value: fullName(s.membre) }, { label: "Objet", value: raisonSortieLabel(s.raison) }, { label: "Montant", value: fcfa(s.montant) }] });
  };

  return (
    <Panel style={{ marginTop: 16 }}>
      <PanelHeading title={title} subtitle={subtitle}
        right={<Segmented value={vue} onChange={(v) => setVue(v as "attente" | "toutes")} options={[{ value: "attente", label: "À décider" }, { value: "toutes", label: "Toutes" }]} />} />
      <AsyncContent isLoading={q.isLoading} error={q.error} onRetry={() => q.refetch()} isEmpty={rows.length === 0}
        emptyTitle={vue === "attente" ? "Aucune demande en attente" : "Aucune demande"}>
        <DataTable<Sortie>
          rows={rows} keyOf={(s) => s.id} onRowPress={setSel}
          columns={[
            { key: "m", title: "Membre", flex: 2, render: (s) => <MemberCell first={s.membre?.prenom} last={s.membre?.nom} sub={dateTime(s.dateSortie)} id={s.membre?.id} /> },
            { key: "o", title: "Objet", flex: 1.2, render: (s) => raisonSortieLabel(s.raison) },
            { key: "a", title: "Montant", flex: 1.1, align: "right", render: (s) => <AmountText text={amount(s.montant)} /> },
            { key: "s", title: "Statut", flex: 1.5, render: (s) => <Badge label={STATUT_SORTIE_LABELS[s.statut] ?? s.statut} tone={toneForSortie(s.statut)} /> },
          ]}
        />
      </AsyncContent>
      {sel ? (
        <Modal visible title={raisonSortieLabel(sel.raison)} onClose={() => setSel(null)}>
          <KeyValue label="Membre" value={fullName(sel.membre)} />
          <KeyValue label="Montant" value={fcfa(sel.montant)} strong />
          <KeyValue label="Date" value={dateTime(sel.dateSortie)} />
          {sel.motif ? <KeyValue label="Motif" value={sel.motif} /> : null}
          {sel.dureeMois ? <KeyValue label="Durée souhaitée" value={`${sel.dureeMois} mois`} /> : null}
          <KeyValue label="Statut" value={<Badge label={STATUT_SORTIE_LABELS[sel.statut] ?? sel.statut} tone={toneForSortie(sel.statut)} />} />
          {op.canWrite ? (
            <View style={styles.actions}>
              {sel.statut === "en_attente_secretaire_general" ? <>
                <Button title="Refuser" variant="secondary" onPress={() => decide(sel, "ref1")} style={styles.f} />
                <Button title="Valider" icon="check" onPress={() => decide(sel, "acc1")} style={styles.f} />
              </> : sel.statut === "en_attente_tresorier" ? <>
                <Button title="Refuser" variant="secondary" onPress={() => decide(sel, "ref2")} style={styles.f} />
                <Button title="Valider définitivement" icon="check" onPress={() => decide(sel, "acc2")} style={styles.f} />
              </> : sel.statut === "accepte_par_sg_accepte_par_tr" ? (
                <Button title="Confirmer la remise au membre" icon="check-circle" onPress={() => decide(sel, "conf")} style={styles.f} />
              ) : <Text style={styles.muted}>Demande clôturée.</Text>}
            </View>
          ) : <Text style={[styles.muted, { marginTop: 14 }]}>Consultation en lecture seule.</Text>}
        </Modal>
      ) : null}
      {op.element}
    </Panel>
  );
};

const styles = StyleSheet.create({
  actions: { flexDirection: "row", gap: 10, marginTop: 20, flexWrap: "wrap" },
  f: { flex: 1, minWidth: 140 },
  muted: { ...TYPOGRAPHY.small, color: COLORS.mutedForeground },
});
