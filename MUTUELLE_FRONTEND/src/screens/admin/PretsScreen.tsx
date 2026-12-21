import React, { useState } from "react";
import { StyleSheet, Text, View } from "react-native";
import { useQuery } from "@tanstack/react-query";
import {
  AmountText, AsyncContent, Badge, Banner, Button, DataTable, InfoBox, KeyValue, MemberCell, Modal, Panel, PanelHeading, ScreenHeader, Segmented, TextField,
} from "../../components/ui";
import { Page } from "../../components/layout/Page";
import { COLORS, TYPOGRAPHY } from "../../theme/tokens";
import { bilansApi, membresApi, parametresApi, pretsApi, sortiesApi } from "../../services/api";
import { MemberPicker, parseAmount, useMembres, useOperation } from "../common";
import { SortiesPanel } from "./SortiesPanel";
import type { Pret } from "../../types";
import { STATUT_REMBOURSEMENT_LABELS, amount, date, dateTime, fcfa, fullName, percent } from "../../utils/format";

/**
 * Emprunts (L7) : GET /api/prets, GET /api/membres/{id}/eligible-pret, POST /api/sorties/demande-pret,
 * décisions des demandes, GET /api/prets/{id}/remboursements, POST /api/prets/{id}/appliquer-penalite,
 * POST /api/prets/verifier-echeances. Montants et plafonds : calculés par le serveur.
 */
export default function PretsScreen({ breadcrumb }: { breadcrumb: string[] }) {
  const prets = useQuery({ queryKey: ["prets"], queryFn: pretsApi.lister });
  const bilan = useQuery({ queryKey: ["bilan", "global"], queryFn: bilansApi.global });
  const [vue, setVue] = useState<"cours" | "tous">("cours");
  const [sel, setSel] = useState<Pret | null>(null);
  const [form, setForm] = useState(false);
  const op = useOperation();
  const all = (prets.data ?? []).slice().sort((a, b) => (b.datePret ?? "").localeCompare(a.datePret ?? ""));
  const rows = vue === "cours" ? all.filter((p) => p.statut !== "rembourse") : all;

  return (
    <Page>
      <ScreenHeader variant="stack" breadcrumb={breadcrumb} eyebrow="GESTION DE LA MUTUELLE" title="Emprunts"
        subtitle="Une vision claire des emprunts et des remboursements."
        actions={op.canWrite ? <>
          <Button title="Vérifier les échéances" icon="clock" variant="secondary" onPress={() => op.ask({ title: "Vérifier les échéances", message: "Les emprunts arrivés à échéance seront signalés.", run: pretsApi.verifierEcheances, success: "Échéances vérifiées" })} />
          <Button title="Demander un emprunt" icon="plus" onPress={() => setForm(true)} />
        </> : <Badge label="Lecture seule" tone="info" />} />
      <Banner icon="credit-card" eyebrow="Encours des emprunts" title={bilan.data ? fcfa(bilan.data.pretsEnCours.resteDu) : "…"}
        text={bilan.data ? `${amount(bilan.data.pretsEnCours.nombre)} emprunts en cours · montant total prêté ${fcfa(bilan.data.pretsEnCours.montantTotal)}` : undefined} />

      <Panel style={{ marginTop: 16 }}>
        <PanelHeading title="Suivi des emprunts" subtitle="Emprunts accordés aux membres."
          right={<Segmented value={vue} onChange={(v) => setVue(v as "cours" | "tous")} options={[{ value: "cours", label: "En cours" }, { value: "tous", label: "Tous" }]} />} />
        <AsyncContent isLoading={prets.isLoading} error={prets.error} onRetry={() => prets.refetch()} isEmpty={rows.length === 0} emptyTitle="Aucun emprunt">
          <DataTable<Pret>
            rows={rows} keyOf={(p) => p.id} onRowPress={setSel}
            columns={[
              { key: "m", title: "Membre", flex: 2, render: (p) => <MemberCell first={p.membre?.prenom} last={p.membre?.nom} sub={`Accordé le ${date(p.datePret)}`} id={p.membre?.id} /> },
              { key: "a", title: "Montant", flex: 1.1, align: "right", render: (p) => <AmountText text={amount(p.montant)} /> },
              { key: "r", title: "À rembourser", flex: 1.1, align: "right", render: (p) => <AmountText text={amount(p.montantARembourser)} /> },
              { key: "e", title: "Échéance", flex: 1, render: (p) => date(p.dateEcheance) },
              { key: "s", title: "Statut", flex: 1, render: (p) => <Badge label={p.statut === "rembourse" ? "Remboursé" : "En cours"} tone={p.statut === "rembourse" ? "good" : "warning"} /> },
            ]}
          />
        </AsyncContent>
      </Panel>

      <SortiesPanel title="Demandes d'emprunt" subtitle="Validation des demandes par la Secrétaire générale." filter={(s) => s.raison === "pret"} />

      {sel ? <PretDetail pret={sel} onClose={() => setSel(null)} canWrite={op.canWrite} onPenalty={() => {
        const p = sel; setSel(null);
        op.ask({ title: "Appliquer la pénalité de retard", confirmLabel: "Appliquer la pénalité",
          message: "Tant que l'emprunt n'est pas remboursé, une pénalité s'ajoute au montant à rembourser à l'échéance, puis tous les 3 mois. Elle est aussi appliquée automatiquement chaque jour.",
          details: [{ label: "Membre", value: fullName(p.membre) }, { label: "Prêt du", value: date(p.datePret) }], destructive: true,
          run: () => pretsApi.appliquerPenalite(p.id), success: "Pénalité appliquée" });
      }} /> : null}
      {form ? <DemandePretForm onClose={() => setForm(false)} onSubmit={(mid, montant, nom) => {
        setForm(false);
        op.ask({ title: "Enregistrer la demande d'emprunt", message: "La demande sera soumise aux validations.", details: [{ label: "Membre", value: nom }, { label: "Montant demandé", value: fcfa(montant) }],
          run: () => sortiesApi.demandePret(mid, montant), success: "Demande d'emprunt enregistrée", successMessage: "Elle apparaît dans « Demandes d'emprunt ». " });
      }} /> : null}
      {op.element}
    </Page>
  );
}

const PretDetail: React.FC<{ pret: Pret; onClose: () => void; canWrite: boolean; onPenalty: () => void }> = ({ pret, onClose, canWrite, onPenalty }) => {
  const r = useQuery({ queryKey: ["remboursements", "pret", pret.id], queryFn: () => pretsApi.remboursements(pret.id) });
  return (
    <Modal visible title={`Emprunt de ${fullName(pret.membre)}`} onClose={onClose}>
      <KeyValue label="Montant emprunté" value={fcfa(pret.montant)} strong />
      <KeyValue label={`Intérêt retenu à l'octroi (${percent(pret.tauxInteret)})`} value={fcfa(pret.interetRetenu)} />
      <KeyValue label="Montant remis au membre" value={fcfa(pret.montantRemis)} />
      <KeyValue label="Montant à rembourser" value={fcfa(pret.montantARembourser)} strong />
      <KeyValue label="Date du prêt" value={date(pret.datePret)} />
      <KeyValue label="Échéance" value={date(pret.dateEcheance)} />
      <KeyValue label="Statut" value={pret.statut === "rembourse" ? "Remboursé" : "En cours"} />
      <KeyValue label="Pénalités de retard" value={pret.penalitesAppliquees ? `${pret.penalitesAppliquees} (dernière le ${date(pret.dateDernierePenalite)})` : "Aucune"} />
      <Text style={styles.muted}>Après l'échéance, une pénalité de retard s'ajoute au montant à rembourser, puis tous les 3 mois tant que l'emprunt n'est pas remboursé.</Text>
      <Text style={styles.section}>Remboursements de ce prêt</Text>
      {r.isLoading ? <Text style={styles.muted}>Chargement…</Text> : (r.data ?? []).length === 0 ? <Text style={styles.muted}>Aucun remboursement enregistré.</Text> :
        (r.data ?? []).map((x) => <KeyValue key={x.id} label={dateTime(x.dateRemboursement)} value={`${fcfa(x.montant)} · ${STATUT_REMBOURSEMENT_LABELS[x.statut ?? ""] ?? x.statut ?? ""}`} />)}
      {canWrite && pret.statut !== "rembourse" ? <Button title="Appliquer la pénalité de retard" icon="alert-triangle" variant="secondary" onPress={onPenalty} fullWidth style={{ marginTop: 20 }} /> : null}
    </Modal>
  );
};

const DemandePretForm: React.FC<{ onClose: () => void; onSubmit: (mid: string, montant: number, nom: string) => void }> = ({ onClose, onSubmit }) => {
  const membres = useMembres();
  const [mid, setMid] = useState("");
  const [raw, setRaw] = useState("");
  const [err, setErr] = useState<string | null>(null);
  const elig = useQuery({ queryKey: ["eligible-pret", mid], queryFn: () => membresApi.eligibilitePret(mid), enabled: !!mid, retry: 0 });
  const params = useQuery({ queryKey: ["parametres"], queryFn: parametresApi.lire });
  const saisi = parseAmount(raw);
  const taux = params.data?.tauxInteretEmprunts;
  // Aperçu d'affichage, sur la règle du serveur (intérêt = montant × taux, arrondi à l'unité inférieure).
  const retenu = saisi !== null && taux != null ? Math.floor(saisi * taux) : null;
  const submit = () => {
    const n = parseAmount(raw);
    if (!mid) return setErr("Choisissez un membre.");
    if (n === null) return setErr("Saisissez un montant positif.");
    onSubmit(mid, n, fullName(membres.data?.find((m) => m.id === mid)));
  };
  return (
    <Modal visible title="Nouvel emprunt" onClose={onClose}>
      <Text style={styles.muted}>L'éligibilité et le montant maximum sont vérifiés à l'enregistrement.</Text>
      <MemberPicker value={mid} onChange={(v) => { setMid(v); setErr(null); }} />
      {mid ? (
        <InfoBox>
          {elig.isLoading ? <Text style={styles.muted}>Vérification de l'éligibilité…</Text> : elig.data ? (
            <>
              <Badge label={elig.data.eligible ? "Éligible" : "Non éligible"} tone={elig.data.eligible ? "good" : "warning"} />
              {elig.data.montantMaximum != null ? <KeyValue label="Plafond autorisé" value={fcfa(elig.data.montantMaximum)} strong /> : null}
              {elig.data.message ? <Text style={[styles.muted, { marginTop: 8 }]}>{elig.data.message}</Text> : null}
            </>
          ) : <Text style={styles.muted}>Éligibilité indisponible.</Text>}
        </InfoBox>
      ) : null}
      <TextField label="Montant demandé (FCFA)" value={raw} onChangeText={setRaw} keyboardType="numeric" placeholder="Ex. 500000" error={err} />
      {saisi !== null && retenu !== null ? (
        <InfoBox>
          <KeyValue label="Montant demandé" value={fcfa(saisi)} />
          <KeyValue label={`Retenu à l'octroi (${percent(taux)})`} value={fcfa(retenu)} />
          <KeyValue label="Montant remis au membre" value={fcfa(saisi - retenu)} strong />
          <KeyValue label="Montant à rembourser" value={fcfa(saisi)} strong />
          <Text style={styles.muted}>Durée : {params.data?.dureeMaximaleEmprunt ?? 3} mois. Ensuite, pénalité de {fcfa(params.data?.montantPenaliteRetard)} tous les 3 mois.</Text>
        </InfoBox>
      ) : null}
      <Button title="Vérifier" iconRight="arrow-up-right" onPress={submit} fullWidth style={{ marginTop: 22 }} disabled={elig.data?.eligible === false} />
    </Modal>
  );
};

const styles = StyleSheet.create({
  muted: { ...TYPOGRAPHY.small, color: COLORS.mutedForeground },
  section: { ...TYPOGRAPHY.eyebrow, color: COLORS.primary, marginTop: 16, marginBottom: 2 },
});
