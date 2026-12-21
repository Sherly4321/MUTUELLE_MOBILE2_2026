import React, { useState } from "react";
import { StyleSheet, Text, View } from "react-native";
import { useQuery } from "@tanstack/react-query";
import { AsyncContent, Badge, Banner, Button, DataTable, InfoBox, KeyValue, Modal, Panel, PanelHeading, ScreenHeader, TextField } from "../../components/ui";
import { Page } from "../../components/layout/Page";
import { COLORS, TYPOGRAPHY } from "../../theme/tokens";
import { exercicesApi, renflouementsApi } from "../../services/api";
import { useOperation } from "../common";
import type { Exercice } from "../../types";
import { date, fcfa } from "../../utils/format";

const iso = (d: Date) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
const ISO_RE = /^\d{4}-\d{2}-\d{2}$/;

/**
 * Exercices (L6) : GET /api/exercices, GET /api/exercices/en-cours, POST ouvrir, ouvrir-force, cloturer.
 * Les dates de début et de fin sont fixées à l'ouverture ; le serveur refuse une clôture avant la date de fin.
 * Le renflouement est calculé par le serveur à la clôture (aperçu : GET /api/renflouements/simulation).
 */
export default function ExercicesScreen({ breadcrumb }: { breadcrumb: string[] }) {
  const list = useQuery({ queryKey: ["exercices"], queryFn: exercicesApi.lister });
  const enCours = useQuery({ queryKey: ["exercice-en-cours"], queryFn: exercicesApi.enCours, retry: 0 });
  const simu = useQuery({ queryKey: ["renflouement", "simulation"], queryFn: renflouementsApi.simulation, retry: 0, enabled: !!enCours.data });
  const op = useOperation();
  const [form, setForm] = useState<null | { force: boolean }>(null);
  const rows = (list.data ?? []).slice().sort((a, b) => (b.dateOuverture ?? "").localeCompare(a.dateOuverture ?? ""));
  const ex = enCours.data;
  const open = !!ex;

  return (
    <Page>
      <ScreenHeader variant="stack" breadcrumb={breadcrumb} eyebrow="EXERCICES & SESSIONS" title="Exercices"
        subtitle="Organisez et suivez les exercices annuels de votre mutuelle."
        actions={op.canWrite ? (open
          ? <Button title="Clôturer l'exercice" icon="lock" variant="danger" onPress={() => op.ask({
              title: "Clôturer l'exercice", destructive: true,
              message: "Opération irréversible : le renflouement est calculé à partir des dépenses de l'exercice, puis l'exercice est figé. Impossible avant la date de fin prévue.",
              details: [
                { label: "Exercice ouvert le", value: date(ex?.dateOuverture) },
                { label: "Fin prévue", value: ex?.dateFinPrevue ? date(ex.dateFinPrevue) : "Non fixée" },
                ...(simu.data ? [{ label: "Renflouement par membre", value: fcfa(simu.data.partTotale) }] : []),
              ],
              run: exercicesApi.cloturer, success: "Exercice clôturé" })} />
          : <>
              <Button title="Ouvrir un exercice" icon="unlock" onPress={() => setForm({ force: false })} />
              <Button title="Forcer l'ouverture" icon="alert-triangle" variant="secondary" onPress={() => setForm({ force: true })} />
            </>) : <Badge label="Lecture seule" tone="info" />} />
      <Banner icon="calendar" eyebrow="Exercice en cours"
        title={ex ? `Du ${date(ex.dateOuverture)} au ${ex.dateFinPrevue ? date(ex.dateFinPrevue) : "—"}` : enCours.isLoading ? "…" : "Aucun exercice en cours"}
        text={ex ? (ex.dateFinPrevue ? "L'exercice ne peut pas être clôturé avant sa date de fin." : "Aucune date de fin n'a été fixée pour cet exercice.") : undefined} />
      {ex ? (
        <InfoBox style={{ marginTop: 16 }}>
          <Text style={[TYPOGRAPHY.h3, { color: COLORS.primary }]}>Aperçu de la clôture</Text>
          {simu.isLoading ? <Text style={styles.muted}>Calcul…</Text> : simu.data ? (
            <View style={{ marginTop: 6 }}>
              <KeyValue label="Dépenses d'assistance (→ caisse solidarité)" value={fcfa(simu.data.totalAssistances)} />
              <KeyValue label="Agapé, prime du bureau, fonctionnement (→ caisse inscription)" value={fcfa(simu.data.totalFonctionnement)} />
              <KeyValue label="Membres à jour" value={String(simu.data.nbMembresAJour)} />
              <KeyValue label="Renflouement par membre" value={`${fcfa(simu.data.partTotale)} (solidarité ${fcfa(simu.data.partSolidarite)} + inscription ${fcfa(simu.data.partInscription)})`} strong />
            </View>
          ) : <Text style={styles.muted}>Aperçu indisponible.</Text>}
        </InfoBox>
      ) : null}
      <Panel>
        <PanelHeading title="Historique des exercices" subtitle="Exercices ouverts et clôturés." />
        <AsyncContent isLoading={list.isLoading} error={list.error} onRetry={() => list.refetch()} isEmpty={rows.length === 0} emptyTitle="Aucun exercice">
          <DataTable<Exercice>
            rows={rows} keyOf={(e) => e.id}
            columns={[
              { key: "o", title: "Ouverture", flex: 1, render: (e) => date(e.dateOuverture) },
              { key: "p", title: "Fin prévue", flex: 1, render: (e) => date(e.dateFinPrevue) },
              { key: "f", title: "Fermeture", flex: 1, render: (e) => date(e.dateFermeture) },
              { key: "s", title: "Statut", flex: 1, render: (e) => <Badge label={e.statut === "en cours" ? "En cours" : e.statut === "ferme" ? "Clôturé" : e.statut} tone={e.statut === "en cours" ? "good" : "neutral"} /> },
            ]}
          />
        </AsyncContent>
      </Panel>
      {form ? <OuvertureForm force={form.force} onClose={() => setForm(null)} onSubmit={(dateDebut, dateFin) => {
        const force = form.force;
        setForm(null);
        op.ask({
          title: force ? "Ouverture forcée" : "Ouvrir un nouvel exercice", destructive: force,
          message: force ? "Opération sensible, inscrite à l'historique. À n'utiliser qu'en cas de besoin." : "Les paramètres sont fixés pour la durée de l'exercice.",
          details: [{ label: "Début", value: date(dateDebut) }, { label: "Fin prévue", value: date(dateFin) }],
          run: () => (force ? exercicesApi.ouvrirForce : exercicesApi.ouvrir)({ dateDebut, dateFin }),
          success: "Exercice ouvert",
        });
      }} /> : null}
      {op.element}
    </Page>
  );
}

const OuvertureForm: React.FC<{ force: boolean; onClose: () => void; onSubmit: (debut: string, fin: string) => void }> = ({ force, onClose, onSubmit }) => {
  const today = new Date();
  const inAYear = new Date(today.getFullYear() + 1, today.getMonth(), today.getDate() - 1);
  const [debut, setDebut] = useState(iso(today));
  const [fin, setFin] = useState(iso(inAYear));
  const [err, setErr] = useState<string | null>(null);
  const submit = () => {
    if (!ISO_RE.test(debut) || !ISO_RE.test(fin)) return setErr("Dates au format AAAA-MM-JJ.");
    if (fin <= debut) return setErr("La date de fin doit être après la date de début.");
    onSubmit(debut, fin);
  };
  return (
    <Modal visible title={force ? "Ouverture forcée" : "Nouvel exercice"} onClose={onClose}>
      <Text style={styles.muted}>Fixez la période de l'exercice (12 mois par défaut). Il ne pourra pas être clôturé avant la date de fin.</Text>
      <TextField label="Date de début (AAAA-MM-JJ)" value={debut} onChangeText={setDebut} placeholder="2027-01-01" />
      <TextField label="Date de fin (AAAA-MM-JJ)" value={fin} onChangeText={setFin} placeholder="2027-12-31" error={err} />
      <Button title="Vérifier" iconRight="arrow-up-right" onPress={submit} fullWidth style={{ marginTop: 22 }} />
    </Modal>
  );
};

const styles = StyleSheet.create({ muted: { ...TYPOGRAPHY.small, color: COLORS.mutedForeground } });
