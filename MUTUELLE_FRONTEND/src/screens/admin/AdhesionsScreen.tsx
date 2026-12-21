import React, { useState } from "react";
import { Platform, StyleSheet, Text, View } from "react-native";
import { useQuery } from "@tanstack/react-query";
import { AsyncContent, Badge, Banner, Button, DataTable, KeyValue, Modal, Panel, PanelHeading, ScreenHeader, Segmented, TextField } from "../../components/ui";
import type { BadgeTone } from "../../components/ui";
import { Page } from "../../components/layout/Page";
import { COLORS, TYPOGRAPHY } from "../../theme/tokens";
import { adhesionsApi } from "../../services/api";
import { useOperation } from "../common";
import { useSession } from "../../session/SessionContext";
import { CredentialsModal } from "./MembresScreen";
import type { DemandeAdhesion, Membre, StatutAdhesion } from "../../types";
import { dateTime, fullName } from "../../utils/format";

const STATUTS: Record<StatutAdhesion, { label: string; tone: BadgeTone }> = {
  EN_ATTENTE: { label: "En attente", tone: "warning" },
  VALIDEE: { label: "Validée", tone: "good" },
  REJETEE: { label: "Rejetée", tone: "inactive" },
};

/** Lien public du formulaire, à transmettre aux candidats. */
const lienAdhesion = (): string => {
  const origin = Platform.OS === "web" ? (globalThis as { location?: { origin?: string } }).location?.origin : undefined;
  return `${origin ?? ""}/adhesion`;
};

/**
 * Demandes d'adhésion (réunion §3.11) : le SG reçoit les demandes du formulaire public,
 * les valide (création du compte, identifiants aléatoires, parrain) ou les rejette.
 */
export default function AdhesionsScreen({ breadcrumb }: { breadcrumb: string[] }) {
  const { user } = useSession();
  const isSg = user?.role === "SG";
  const [statut, setStatut] = useState<string>("EN_ATTENTE");
  const list = useQuery({ queryKey: ["adhesions", statut], queryFn: () => adhesionsApi.lister((statut || undefined) as StatutAdhesion | undefined) });
  const [detail, setDetail] = useState<DemandeAdhesion | null>(null);
  const [rejet, setRejet] = useState<DemandeAdhesion | null>(null);
  const [credentials, setCredentials] = useState<Membre | null>(null);
  const op = useOperation();
  const rows = list.data ?? [];
  const lien = lienAdhesion();

  const valider = (d: DemandeAdhesion) => {
    setDetail(null);
    op.ask({
      title: "Valider l'adhésion",
      message: "Le compte du membre est créé avec un mot de passe aléatoire ; l'inscription est enregistrée comme payée.",
      details: [{ label: "Candidat", value: fullName(d) }, { label: "E-mail", value: d.couriel }, { label: "Parrain", value: d.parrainNom ?? "Aucun" }],
      run: () => adhesionsApi.valider(d.id),
      success: "Adhésion validée",
      onDone: (r) => setCredentials((r as { membre: Membre }).membre),
    });
  };

  return (
    <Page>
      <ScreenHeader variant="stack" breadcrumb={breadcrumb} eyebrow="SECRÉTARIAT GÉNÉRAL" title="Demandes d'adhésion"
        subtitle="Les candidats remplissent le formulaire en ligne ; vous seul validez leur adhésion."
        actions={!isSg ? <Badge label="Lecture seule" tone="info" /> : undefined} />
      <Banner icon="link" eyebrow="Lien à transmettre aux candidats" title={lien}
        text="Le candidat peut aussi ouvrir « Demander mon adhésion » depuis la page de connexion." />
      <Panel style={{ marginTop: 16 }}>
        <View style={styles.filters}>
          <Segmented value={statut} onChange={setStatut} options={[
            { value: "EN_ATTENTE", label: "En attente" }, { value: "VALIDEE", label: "Validées" },
            { value: "REJETEE", label: "Rejetées" }, { value: "", label: "Toutes" },
          ]} />
        </View>
        <AsyncContent isLoading={list.isLoading} error={list.error} onRetry={() => list.refetch()} isEmpty={rows.length === 0}
          emptyTitle="Aucune demande">
          <DataTable<DemandeAdhesion>
            rows={rows} keyOf={(d) => d.id} onRowPress={setDetail}
            columns={[
              { key: "n", title: "Candidat", flex: 2, render: (d) => fullName(d) },
              { key: "c", title: "Contact", flex: 2, render: (d) => `${d.couriel} · ${d.telephone}` },
              { key: "p", title: "Parrain", flex: 1.4, render: (d) => d.parrainNom ?? "—" },
              { key: "d", title: "Reçue le", flex: 1.2, render: (d) => dateTime(d.dateDemande) },
              { key: "s", title: "Statut", flex: 1, render: (d) => <Badge label={STATUTS[d.statut].label} tone={STATUTS[d.statut].tone} /> },
            ]}
          />
        </AsyncContent>
      </Panel>

      {detail ? (
        <Modal visible title="Demande d'adhésion" onClose={() => setDetail(null)}>
          <View style={{ gap: 8 }}>
            <KeyValue label="Candidat" value={fullName(detail)} strong />
            <KeyValue label="E-mail" value={detail.couriel} />
            <KeyValue label="Téléphone" value={detail.telephone} />
            <KeyValue label="Parrain" value={detail.parrainNom ?? "Aucun"} />
            <KeyValue label="Reçue le" value={dateTime(detail.dateDemande)} />
            <KeyValue label="Statut" value={STATUTS[detail.statut].label} />
            {detail.message ? <Text style={[TYPOGRAPHY.body, { color: COLORS.foreground }]}>« {detail.message} »</Text> : null}
            {detail.motifRejet ? <KeyValue label="Motif du rejet" value={detail.motifRejet} /> : null}
            {isSg && detail.statut === "EN_ATTENTE" ? (
              <View style={styles.actions}>
                <Button title="Rejeter" variant="danger" icon="x" onPress={() => { setRejet(detail); setDetail(null); }} />
                <Button title="Valider l'adhésion" icon="check" onPress={() => valider(detail)} />
              </View>
            ) : null}
          </View>
        </Modal>
      ) : null}

      {rejet ? <RejetForm demande={rejet} onClose={() => setRejet(null)} onSubmit={(motif) => {
        const d = rejet; setRejet(null);
        op.ask({
          title: "Rejeter la demande", destructive: true,
          details: [{ label: "Candidat", value: fullName(d) }, { label: "Motif", value: motif || "—" }],
          run: () => adhesionsApi.rejeter(d.id, motif || undefined), success: "Demande rejetée",
        });
      }} /> : null}
      {credentials ? <CredentialsModal membre={credentials} onClose={() => setCredentials(null)} /> : null}
      {op.element}
    </Page>
  );
}

const RejetForm: React.FC<{ demande: DemandeAdhesion; onClose: () => void; onSubmit: (motif: string) => void }> = ({ demande, onClose, onSubmit }) => {
  const [motif, setMotif] = useState("");
  return (
    <Modal visible title={`Rejeter la demande de ${fullName(demande)}`} onClose={onClose}>
      <TextField label="Motif (facultatif)" value={motif} onChangeText={setMotif} multiline maxLength={500} />
      <View style={styles.actions}>
        <Button title="Annuler" variant="ghost" onPress={onClose} />
        <Button title="Continuer" variant="danger" onPress={() => onSubmit(motif.trim())} />
      </View>
    </Modal>
  );
};

const styles = StyleSheet.create({
  filters: { padding: 14, gap: 10 },
  actions: { flexDirection: "row", gap: 8, justifyContent: "flex-end", flexWrap: "wrap", marginTop: 12 },
});
