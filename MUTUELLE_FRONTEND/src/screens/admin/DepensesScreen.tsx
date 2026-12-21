import React, { useState } from "react";
import { StyleSheet, Text } from "react-native";
import { useQuery } from "@tanstack/react-query";
import { AmountText, AsyncContent, Badge, Banner, Button, DataTable, Modal, Panel, PanelHeading, ScreenHeader, Select, TextField } from "../../components/ui";
import { Page } from "../../components/layout/Page";
import { COLORS, TYPOGRAPHY } from "../../theme/tokens";
import { depensesApi, exercicesApi, parametresApi } from "../../services/api";
import { parseAmount, useOperation } from "../common";
import type { Depense, NatureDepense } from "../../types";
import { amount, dateTime, fcfa } from "../../utils/format";

export const NATURE_LABELS: Record<NatureDepense, string> = {
  AGAPE: "Agapé",
  PRIME_BUREAU: "Prime du bureau",
  AUTRE_FONCTIONNEMENT: "Autre dépense de fonctionnement",
};

/**
 * Dépenses de fonctionnement (réunion §3.1) : agapé, prime annuelle du bureau, autres sorties.
 * Elles sont prises sur la caisse d'inscription et entrent dans le renflouement de fin d'exercice.
 */
export default function DepensesScreen({ breadcrumb }: { breadcrumb: string[] }) {
  const enCours = useQuery({ queryKey: ["exercice-en-cours"], queryFn: exercicesApi.enCours, retry: 0 });
  const params = useQuery({ queryKey: ["parametres"], queryFn: parametresApi.lire });
  const exId = enCours.data?.id;
  const list = useQuery({ queryKey: ["depenses", exId], queryFn: () => depensesApi.lister(exId), enabled: !!exId });
  const [form, setForm] = useState(false);
  const op = useOperation();
  const rows = list.data ?? [];
  const total = rows.reduce((s, d) => s + Number(d.montant ?? 0), 0);

  return (
    <Page>
      <ScreenHeader variant="stack" breadcrumb={breadcrumb} eyebrow="CAISSE D'INSCRIPTION" title="Dépenses de fonctionnement"
        subtitle="Agapé, prime du bureau et autres dépenses : elles seront renflouées en fin d'exercice."
        actions={op.canWrite ? <Button title="Enregistrer une dépense" icon="plus" onPress={() => setForm(true)} disabled={!exId} /> : <Badge label="Lecture seule" tone="info" />} />
      <Banner icon="shopping-bag" eyebrow="Caisse d'inscription" title={params.data ? fcfa(params.data.caisseInscriptions) : "…"}
        text={exId ? `Dépenses de l'exercice en cours : ${fcfa(total)}` : "Aucun exercice en cours : aucune dépense ne peut être enregistrée."} />
      <Panel style={{ marginTop: 16 }}>
        <PanelHeading title="Dépenses de l'exercice" subtitle="Elles entrent dans la part « inscription » du renflouement." />
        <AsyncContent isLoading={list.isLoading && !!exId} error={list.error} onRetry={() => list.refetch()} isEmpty={rows.length === 0} emptyTitle="Aucune dépense enregistrée">
          <DataTable<Depense>
            rows={rows} keyOf={(d) => d.id}
            columns={[
              { key: "n", title: "Nature", flex: 1.4, render: (d) => NATURE_LABELS[d.nature] ?? d.nature },
              { key: "l", title: "Libellé", flex: 2, render: (d) => d.libelle ?? "—" },
              { key: "d", title: "Date", flex: 1.2, render: (d) => dateTime(d.dateDepense) },
              { key: "m", title: "Montant", flex: 1, align: "right", render: (d) => <AmountText text={amount(d.montant)} direction="out" /> },
            ]}
          />
        </AsyncContent>
      </Panel>
      {form ? <DepenseForm onClose={() => setForm(false)} onSubmit={(nature, montant, libelle) => {
        setForm(false);
        op.ask({ title: "Enregistrer la dépense", message: "Le montant est prélevé sur la caisse d'inscription.",
          details: [{ label: "Nature", value: NATURE_LABELS[nature] }, { label: "Montant", value: fcfa(montant) }],
          run: () => depensesApi.creer(nature, montant, libelle), success: "Dépense enregistrée" });
      }} /> : null}
      {op.element}
    </Page>
  );
}

const DepenseForm: React.FC<{ onClose: () => void; onSubmit: (n: NatureDepense, montant: number, libelle?: string) => void }> = ({ onClose, onSubmit }) => {
  const [nature, setNature] = useState<NatureDepense>("AGAPE");
  const [raw, setRaw] = useState("");
  const [libelle, setLibelle] = useState("");
  const [err, setErr] = useState<string | null>(null);
  const submit = () => {
    const n = parseAmount(raw);
    if (n === null) return setErr("Saisissez un montant positif.");
    onSubmit(nature, n, libelle.trim() || undefined);
  };
  return (
    <Modal visible title="Nouvelle dépense" onClose={onClose}>
      <Text style={styles.muted}>La caisse d'inscription doit couvrir le montant.</Text>
      <Select label="Nature" value={nature} onChange={(v) => setNature(v as NatureDepense)}
        options={(Object.keys(NATURE_LABELS) as NatureDepense[]).map((k) => ({ value: k, label: NATURE_LABELS[k] }))} />
      <TextField label="Libellé (facultatif)" value={libelle} onChangeText={setLibelle} placeholder="Ex. Agapé de mars" />
      <TextField label="Montant (FCFA)" value={raw} onChangeText={setRaw} keyboardType="numeric" placeholder="Ex. 20000" error={err} />
      <Button title="Vérifier" iconRight="arrow-up-right" onPress={submit} fullWidth style={{ marginTop: 22 }} />
    </Modal>
  );
};

const styles = StyleSheet.create({ muted: { ...TYPOGRAPHY.small, color: COLORS.mutedForeground } });
