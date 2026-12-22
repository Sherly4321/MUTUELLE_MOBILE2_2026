import React, { useState } from "react";
import { StyleSheet, Text, View } from "react-native";
import { useQuery } from "@tanstack/react-query";
import {
  AmountText, AsyncContent, Badge, Button, DataTable, InfoBox, KeyValue, Modal, Panel, PanelHeading, ScreenHeader, Segmented, Select, TextField,
} from "../../components/ui";
import { Page } from "../../components/layout/Page";
import { COLORS, TYPOGRAPHY } from "../../theme/tokens";
import { useResponsive } from "../../theme/useResponsive";
import { aidesApi, membresApi, parametresApi, sortiesApi } from "../../services/api";
import { useSession } from "../../session/SessionContext";
import { parseAmount, useOperation } from "../common";
import { toneForSortie } from "../admin/SortiesPanel";
import type { Sortie } from "../../types";
import { STATUT_SORTIE_LABELS, amount, dateTime, fcfa, raisonSortieLabel } from "../../utils/format";

type Onglet = "pret" | "retrait" | "aide";

/** Où en est la demande, en langage simple, pour le membre. */
const etapeMembre = (s: Sortie): string => {
  switch (s.statut) {
    case "en_attente_secretaire_general": return "En attente de la décision de la secrétaire générale.";
    case "en_attente_tresorier": return "Acceptée par la secrétaire générale ; en attente du trésorier.";
    case "accepte_par_sg_accepte_par_tr": return s.raison === "pret" ? "Accordé : l'emprunt est décaissé." : "Acceptée : les fonds vous seront remis.";
    default: return "Demande refusée.";
  }
};

/**
 * Espace membre — mes demandes (emprunt, retrait d'épargne, aide).
 * Le membre remplit sa demande et l'envoie ; le serveur la refuse aussitôt, avec la raison,
 * s'il ne remplit pas les conditions. Sinon elle part chez la secrétaire générale puis le trésorier,
 * et chaque décision arrive dans la cloche.
 */
export default function MemberDemandesScreen() {
  const { user } = useSession();
  const { twoColumns } = useResponsive();
  const id = user?.membreId ?? "";
  const [onglet, setOnglet] = useState<Onglet>("pret");
  const [sel, setSel] = useState<Sortie | null>(null);
  const sorties = useQuery({ queryKey: ["sorties", "membre", id], queryFn: () => membresApi.sorties(id), enabled: !!id });
  const rows = (sorties.data ?? []).slice().sort((a, b) => (b.dateSortie ?? "").localeCompare(a.dateSortie ?? ""));

  return (
    <Page>
      <ScreenHeader breadcrumb={["Espace membre", "Mes demandes"]} eyebrow="MES DEMANDES" title="Faire une demande"
        subtitle="Emprunt, retrait d'épargne ou aide : remplissez le formulaire, la mutuelle vous répond dans la cloche." />
      <View style={[styles.row, !twoColumns && { flexDirection: "column" }]}>
        <Panel padded style={twoColumns ? { flex: 1, minWidth: 0 } : styles.stacked}>
          <Segmented value={onglet} onChange={(v) => setOnglet(v as Onglet)}
            options={[{ value: "pret", label: "Emprunt" }, { value: "retrait", label: "Retrait" }, { value: "aide", label: "Aide" }]} />
          <View style={{ marginTop: 16 }}>
            {onglet === "pret" ? <FormEmprunt membreId={id} /> : onglet === "retrait" ? <FormRetrait membreId={id} /> : <FormAide membreId={id} />}
          </View>
        </Panel>
        <Panel style={twoColumns ? { flex: 1.3, minWidth: 0 } : styles.stacked}>
          <PanelHeading title="Mes demandes" subtitle="Suivi de vos demandes et des décisions du bureau." />
          <AsyncContent isLoading={sorties.isLoading} error={sorties.error} onRetry={() => sorties.refetch()} isEmpty={rows.length === 0}
            emptyTitle="Aucune demande pour le moment" emptyMessage="Vos demandes et leurs décisions apparaîtront ici.">
            <DataTable<Sortie>
              rows={rows} keyOf={(s) => s.id} onRowPress={setSel}
              columns={[
                { key: "o", title: "Objet", flex: 1.3, render: (s) => raisonSortieLabel(s.raison) },
                { key: "a", title: "Montant", flex: 1, align: "right", render: (s) => <AmountText text={amount(s.montant)} /> },
                { key: "s", title: "Statut", flex: 1.4, render: (s) => <Badge label={STATUT_SORTIE_LABELS[s.statut] ?? s.statut} tone={toneForSortie(s.statut)} /> },
              ]}
            />
          </AsyncContent>
        </Panel>
      </View>
      {sel ? (
        <Modal visible title={raisonSortieLabel(sel.raison)} onClose={() => setSel(null)}>
          <KeyValue label="Montant" value={fcfa(sel.montant)} strong />
          <KeyValue label="Envoyée le" value={dateTime(sel.dateSortie)} />
          {sel.motif ? <KeyValue label="Motif" value={sel.motif} /> : null}
          {sel.dureeMois ? <KeyValue label="Durée souhaitée" value={`${sel.dureeMois} mois`} /> : null}
          <KeyValue label="Statut" value={<Badge label={STATUT_SORTIE_LABELS[sel.statut] ?? sel.statut} tone={toneForSortie(sel.statut)} />} />
          <Text style={[styles.muted, { marginTop: 12 }]}>{etapeMembre(sel)}</Text>
        </Modal>
      ) : null}
    </Page>
  );
}

const Eligibilite: React.FC<{ eligible?: boolean; message?: string | null; loading: boolean }> = ({ eligible, message, loading }) =>
  loading ? <Text style={styles.muted}>Vérification de vos conditions…</Text> : (
    <InfoBox style={{ marginBottom: 12 }}>
      <Text style={[styles.eligTitle, { color: eligible ? COLORS.primary : COLORS.warning }]}>
        {eligible ? "Vous remplissez les conditions" : "Conditions non remplies"}
      </Text>
      {message ? <Text style={styles.muted}>{message}</Text> : null}
    </InfoBox>
  );

const FormEmprunt: React.FC<{ membreId: string }> = ({ membreId }) => {
  const op = useOperation();
  const elig = useQuery({ queryKey: ["eligibilite-pret", membreId], queryFn: () => membresApi.eligibilitePret(membreId), enabled: !!membreId });
  const params = useQuery({ queryKey: ["parametres"], queryFn: parametresApi.lire, retry: 0 });
  const dureeMax = params.data?.dureeMaximaleEmprunt ?? 3;
  const [montant, setMontant] = useState("");
  const [duree, setDuree] = useState("");
  const [motif, setMotif] = useState("");
  const [err, setErr] = useState<string | null>(null);
  const plafond = elig.data?.montantMaximum ?? null;

  const envoyer = () => {
    const m = parseAmount(montant);
    const d = Number(duree || dureeMax);
    if (!m) return setErr("Indiquez un montant valide.");
    if (!Number.isInteger(d) || d < 1 || d > dureeMax) return setErr(`La durée doit être comprise entre 1 et ${dureeMax} mois.`);
    if (motif.trim().length < 3) return setErr("Indiquez le motif de l'emprunt.");
    setErr(null);
    op.ask({
      title: "Envoyer ma demande d'emprunt", confirmLabel: "Envoyer",
      message: "Si vous remplissez les conditions, la demande part chez la secrétaire générale. Sinon, elle est refusée aussitôt avec la raison.",
      details: [{ label: "Montant", value: fcfa(m) }, { label: "Durée", value: `${d} mois` }, { label: "Motif", value: motif.trim() }],
      run: () => sortiesApi.demandePret(membreId, m, motif.trim(), d),
      success: "Demande envoyée", successMessage: "La secrétaire générale a été prévenue. Sa décision arrivera dans la cloche.",
      onDone: () => { setMontant(""); setDuree(""); setMotif(""); },
    });
  };

  return (
    <View>
      <Eligibilite eligible={elig.data?.eligible} message={elig.data?.message} loading={elig.isLoading} />
      {plafond !== null ? <KeyValue label={`Montant maximum (épargne × ${elig.data?.facteurEmprunt ?? "—"})`} value={fcfa(plafond)} strong /> : null}
      <TextField label="Montant souhaité (FCFA)" required keyboardType="numeric" value={montant} onChangeText={setMontant} placeholder="Ex. 100000" />
      <TextField label={`Durée de remboursement (1 à ${dureeMax} mois)`} keyboardType="numeric" value={duree} onChangeText={setDuree} placeholder={String(dureeMax)} />
      <TextField label="Motif" required value={motif} onChangeText={setMotif} placeholder="Ex. frais de scolarité" multiline />
      {err ? <Text style={styles.err}>{err}</Text> : null}
      <Text style={[styles.muted, { marginBottom: 12 }]}>Un intérêt est retenu à l'octroi ; vous remboursez le montant emprunté avant l'échéance.</Text>
      <Button title="Envoyer ma demande" icon="send" onPress={envoyer} />
      {op.element}
    </View>
  );
};

const FormRetrait: React.FC<{ membreId: string }> = ({ membreId }) => {
  const op = useOperation();
  const solde = useQuery({ queryKey: ["solde", membreId], queryFn: () => membresApi.soldeTotal(membreId), enabled: !!membreId });
  const [montant, setMontant] = useState("");
  const [err, setErr] = useState<string | null>(null);
  const envoyer = () => {
    const m = parseAmount(montant);
    if (!m) return setErr("Indiquez un montant valide.");
    setErr(null);
    op.ask({
      title: "Demander un retrait d'épargne", confirmLabel: "Envoyer",
      details: [{ label: "Montant", value: fcfa(m) }],
      run: () => sortiesApi.demandeRetrait(membreId, m),
      success: "Demande envoyée", successMessage: "La secrétaire générale a été prévenue. Sa décision arrivera dans la cloche.",
      onDone: () => setMontant(""),
    });
  };
  return (
    <View>
      <KeyValue label="Épargne disponible" value={fcfa(solde.data?.epargne)} strong />
      <TextField label="Montant à retirer (FCFA)" required keyboardType="numeric" value={montant} onChangeText={setMontant} />
      {err ? <Text style={styles.err}>{err}</Text> : null}
      <Button title="Envoyer ma demande" icon="send" onPress={envoyer} />
      {op.element}
    </View>
  );
};

const FormAide: React.FC<{ membreId: string }> = ({ membreId }) => {
  const op = useOperation();
  const elig = useQuery({ queryKey: ["eligibilite-aide", membreId], queryFn: () => membresApi.eligibiliteAide(membreId), enabled: !!membreId });
  const types = useQuery({ queryKey: ["types-aide"], queryFn: aidesApi.types });
  const [type, setType] = useState("");
  const choisi = (types.data ?? []).find((t) => t.typeAide === type);
  const envoyer = () => {
    if (!choisi) return;
    op.ask({
      title: "Demander une aide", confirmLabel: "Envoyer",
      details: [{ label: "Aide", value: raisonSortieLabel(`aide_${choisi.typeAide}`) }, { label: "Montant", value: fcfa(choisi.montant) }],
      run: () => sortiesApi.demandeAide(membreId, choisi.typeAide),
      success: "Demande envoyée", successMessage: "La secrétaire générale a été prévenue. Sa décision arrivera dans la cloche.",
      onDone: () => setType(""),
    });
  };
  return (
    <View>
      <Eligibilite eligible={elig.data?.eligible} message={elig.data?.message} loading={elig.isLoading} />
      <Select label="Type d'aide" value={type} onChange={setType} placeholder="Choisir une aide…"
        options={(types.data ?? []).map((t) => ({ value: t.typeAide, label: `${raisonSortieLabel(`aide_${t.typeAide}`)} · ${fcfa(t.montant)}` }))} />
      <View style={{ height: 12 }} />
      <Button title="Envoyer ma demande" icon="send" onPress={envoyer} disabled={!choisi} />
      {op.element}
    </View>
  );
};

const styles = StyleSheet.create({
  stacked: { width: "100%", flexShrink: 0 },
  row: { flexDirection: "row", gap: 16, marginTop: 16, alignItems: "flex-start" },
  muted: { ...TYPOGRAPHY.small, color: COLORS.mutedForeground },
  eligTitle: { ...TYPOGRAPHY.small, fontFamily: "Inter-SemiBold", marginBottom: 2 },
  err: { ...TYPOGRAPHY.small, color: COLORS.destructive, marginBottom: 10 },
});
