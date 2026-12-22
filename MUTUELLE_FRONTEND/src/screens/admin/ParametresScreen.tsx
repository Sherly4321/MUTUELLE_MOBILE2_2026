import React, { useState } from "react";
import { StyleSheet, Text, View } from "react-native";
import { useQuery } from "@tanstack/react-query";
import { AsyncContent, Badge, Button, KeyValue, Modal, Panel, PanelHeading, ScreenHeader, TextField } from "../../components/ui";
import { Page } from "../../components/layout/Page";
import { AppearancePanel } from "../shared/AppearancePanel";
import { COLORS, TYPOGRAPHY } from "../../theme/tokens";
import { useResponsive } from "../../theme/useResponsive";
import { parametresApi } from "../../services/api";
import { useOperation } from "../common";
import { useSession } from "../../session/SessionContext";
import type { ParametresGeneraux } from "../../types";
import { fcfa, percent } from "../../utils/format";

type Field = { key: keyof ParametresGeneraux; label: string; kind: "fcfa" | "rate" | "int"; unit?: string; editable: boolean };

const GROUPS: { title: string; subtitle: string; fields: Field[] }[] = [
  { title: "Cotisations", subtitle: "Montants par défaut, modifiables par la Secrétaire générale.", fields: [
    { key: "montantInscription", label: "Inscription", kind: "fcfa", editable: true },
    { key: "montantSolidarite", label: "Solidarité", kind: "fcfa", editable: true },
  ] },
  { title: "Emprunts", subtitle: "Règles appliquées aux emprunts.", fields: [
    { key: "tauxInteretEmprunts", label: "Retenue sur emprunt", kind: "rate", editable: true },
    { key: "facteurEmprunt", label: "Plafond (× épargne)", kind: "int", editable: true },
    { key: "dureeMaximaleEmprunt", label: "Durée maximale", kind: "int", unit: "mois", editable: true },
    { key: "montantPenaliteRetard", label: "Pénalité de retard", kind: "fcfa", editable: true },
  ] },
  { title: "Renflouement", subtitle: "Paramètres de calcul du renflouement.", fields: [
    { key: "mensualiteRenflouement", label: "Mensualité", kind: "fcfa", editable: true },
    { key: "nbMoisRenflouement", label: "Nombre de mois", kind: "int", editable: true },
    { key: "complementRenflouement", label: "Complément", kind: "fcfa", editable: true },
    { key: "forfaitRenflouement", label: "Forfait", kind: "fcfa", editable: true },
  ] },
  { title: "Caisses", subtitle: "Soldes des caisses (lecture seule).", fields: [
    { key: "caisseInscriptions", label: "Caisse Inscription", kind: "fcfa", editable: false },
    { key: "caisseSolidarites", label: "Caisse Solidarité", kind: "fcfa", editable: false },
    { key: "caisseEpargnes", label: "Caisse Épargne", kind: "fcfa", editable: false },
  ] },
];

const show = (f: Field, v: unknown) => f.kind === "fcfa" ? fcfa(v) : f.kind === "rate" ? percent(v) : `${v ?? "—"}${f.unit ? ` ${f.unit}` : ""}`;

/** Paramètres globaux (L13) : GET /api/parametres, PUT /api/parametres (Secrétaire générale ; bornes vérifiées par le serveur). */
export default function ParametresScreen({ breadcrumb }: { breadcrumb: string[] }) {
  const { user } = useSession();
  const q = useQuery({ queryKey: ["parametres"], queryFn: parametresApi.lire });
  const [edit, setEdit] = useState(false);
  const op = useOperation();
  const { twoColumns } = useResponsive();
  return (
    <Page>
      <ScreenHeader variant="stack" breadcrumb={breadcrumb} eyebrow="PARAMÉTRAGE" title="Paramètres"
        subtitle="Valeurs en vigueur."
        actions={op.canWrite ? <Button title="Modifier les paramètres" icon="edit-2" onPress={() => setEdit(true)} disabled={!q.data} /> : <Badge label="Lecture seule" tone="info" />} />
      <AsyncContent isLoading={q.isLoading} error={q.error} onRetry={() => q.refetch()} isEmpty={!q.data} emptyTitle="Aucun paramètre">
        <View style={[styles.grid, !twoColumns && { flexDirection: "column" }]}>
          {GROUPS.map((g) => (
            <Panel key={g.title} style={twoColumns ? styles.half : undefined}>
              <PanelHeading title={g.title} subtitle={g.subtitle} />
              <View style={styles.pad}>{g.fields.map((f) => <KeyValue key={f.key} label={f.label} value={show(f, q.data?.[f.key])} strong={!f.editable} />)}</View>
            </Panel>
          ))}
        </View>
      </AsyncContent>
      {/* Seule la secrétaire générale choisit le thème de la mutuelle. */}
      {user?.role === "SG" ? <AppearancePanel style={{ marginTop: 16 }} /> : null}
      {edit && q.data ? <EditForm initial={q.data} onClose={() => setEdit(false)} onSubmit={(next, changes) => {
        setEdit(false);
        op.ask({ title: "Enregistrer les paramètres", message: changes.length ? undefined : "Aucune valeur modifiée.", details: changes,
          run: () => parametresApi.modifier(next), success: "Paramètres enregistrés", successMessage: "Les nouvelles valeurs sont en vigueur." });
      }} /> : null}
      {op.element}
    </Page>
  );
}

const EditForm: React.FC<{ initial: ParametresGeneraux; onClose: () => void; onSubmit: (p: ParametresGeneraux, changes: { label: string; value: string }[]) => void }> = ({ initial, onClose, onSubmit }) => {
  const editable = GROUPS.flatMap((g) => g.fields.filter((f) => f.editable));
  const [vals, setVals] = useState<Record<string, string>>(Object.fromEntries(editable.map((f) => [f.key, String(initial[f.key] ?? "")])));
  const [err, setErr] = useState<string | null>(null);
  return (
    <Modal visible title="Modifier les paramètres" onClose={onClose}>
      <Text style={styles.muted}>Le taux s'exprime en décimal (0.03 = 3 %). Les valeurs hors limites sont refusées.</Text>
      {editable.map((f) => (
        <TextField key={f.key} label={`${f.label}${f.kind === "rate" ? " (décimal)" : f.kind === "fcfa" ? " (FCFA)" : ""}`} value={vals[f.key]} keyboardType="numeric"
          onChangeText={(t) => setVals((v) => ({ ...v, [f.key]: t }))} />
      ))}
      {err ? <Text style={[styles.muted, { color: COLORS.destructive, marginTop: 10 }]}>{err}</Text> : null}
      <Button title="Vérifier" iconRight="arrow-up-right" fullWidth style={{ marginTop: 22 }} onPress={() => {
        const next: ParametresGeneraux = { ...initial };
        const changes: { label: string; value: string }[] = [];
        for (const f of editable) {
          const n = Number(vals[f.key].replace(/\s/g, "").replace(",", "."));
          if (!Number.isFinite(n) || n < 0) return setErr(`Valeur invalide pour « ${f.label} ».`);
          if (n !== Number(initial[f.key])) changes.push({ label: f.label, value: `${show(f, initial[f.key])} → ${show(f, n)}` });
          (next as unknown as Record<string, number>)[f.key] = n;
        }
        onSubmit(next, changes);
      }} />
    </Modal>
  );
};

const styles = StyleSheet.create({
  grid: { flexDirection: "row", flexWrap: "wrap", gap: 16 },
  half: { width: "48.8%" },
  pad: { paddingHorizontal: 21, paddingBottom: 14 },
  muted: { ...TYPOGRAPHY.small, color: COLORS.mutedForeground },
});
