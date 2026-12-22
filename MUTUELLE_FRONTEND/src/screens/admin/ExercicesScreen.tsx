import React, { useState } from "react";
import { StyleSheet, Text, View } from "react-native";
import { useQuery } from "@tanstack/react-query";
import { AsyncContent, Badge, Banner, Button, DataTable, InfoBox, KeyValue, Modal, Panel, PanelHeading, ScreenHeader, TextField } from "../../components/ui";
import { Page } from "../../components/layout/Page";
import { COLORS, TYPOGRAPHY } from "../../theme/tokens";
import { exercicesApi, renflouementsApi } from "../../services/api";
import type { OuvertureExercice } from "../../services/api";
import { SessionsPanel } from "../shared/SessionsPanel";
import { useOperation } from "../common";
import type { Exercice } from "../../types";
import { date, fcfa } from "../../utils/format";

const iso = (d: Date) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
const ISO_RE = /^\d{4}-\d{2}-\d{2}$/;

/**
 * Exercices (L6, lot 11) : GET /api/exercices, GET /api/exercices/en-cours, POST ouvrir.
 * La secrétaire générale fixe la date de début, la date de fin et les réunions mensuelles ;
 * personne ne clôture l'exercice : il se clôture de lui-même à sa date de fin (renflouement calculé,
 * emprunts non remboursés reportés). Aperçu du renflouement : GET /api/renflouements/simulation.
 */
export default function ExercicesScreen({ breadcrumb }: { breadcrumb: string[] }) {
  const list = useQuery({ queryKey: ["exercices"], queryFn: exercicesApi.lister });
  const enCours = useQuery({ queryKey: ["exercice-en-cours"], queryFn: exercicesApi.enCours, retry: 0 });
  const simu = useQuery({ queryKey: ["renflouement", "simulation"], queryFn: renflouementsApi.simulation, retry: 0, enabled: !!enCours.data });
  const op = useOperation();
  const [form, setForm] = useState(false);
  const [param, setParam] = useState(false);
  const [vu, setVu] = useState<Exercice | null>(null);
  const rows = (list.data ?? []).slice().sort((a, b) => (b.dateOuverture ?? "").localeCompare(a.dateOuverture ?? ""));
  const ex = enCours.data;
  const open = !!ex;

  return (
    <Page>
      <ScreenHeader variant="stack" breadcrumb={breadcrumb} eyebrow="EXERCICES & SESSIONS" title="Exercices"
        subtitle="Paramétrez les exercices et leurs réunions ; la clôture est automatique à la date de fin."
        actions={op.canWrite ? (open ? (ex?.dateFinPrevue ? <Badge label="Clôture automatique" tone="info" />
            : <Button title="Fixer la date de fin" icon="calendar" onPress={() => setParam(true)} />)
          : <Button title="Ouvrir un exercice" icon="unlock" onPress={() => setForm(true)} />) : <Badge label="Lecture seule" tone="info" />} />
      <Banner icon="calendar" eyebrow="Exercice en cours"
        title={ex ? `Du ${date(ex.dateOuverture)} au ${ex.dateFinPrevue ? date(ex.dateFinPrevue) : "—"}` : enCours.isLoading ? "…" : "Aucun exercice en cours"}
        text={ex ? (ex.dateFinPrevue ? `Clôture automatique le ${date(ex.dateFinPrevue)} : personne ne peut le clôturer avant.` : "Aucune date de fin n'a été fixée : fixez-la, avec les réunions mensuelles, pour que l'exercice se clôture de lui-même.") : "Ouvrez le prochain exercice : date de début, date de fin et réunions mensuelles."} />
      {ex ? (
        <InfoBox style={{ marginTop: 16 }}>
          <Text style={[TYPOGRAPHY.h3, { color: COLORS.primary }]}>Aperçu de la clôture</Text>
          {simu.isLoading ? <Text style={styles.muted}>Calcul…</Text> : simu.data ? (
            <View style={{ marginTop: 6 }}>
              <KeyValue label="Dépenses d'assistance (→ caisse solidarité)" value={fcfa(simu.data.totalAssistances)} />
              <KeyValue label="Agapé, prime du bureau, fonctionnement (→ caisse inscription)" value={fcfa(simu.data.totalFonctionnement)} />
              <KeyValue label="Membres à jour" value={String(simu.data.nbMembresAJour)} />
              <KeyValue label="Renflouement par membre" value={`${fcfa(simu.data.partTotale)} (solidarité ${fcfa(simu.data.partSolidarite)} + inscription ${fcfa(simu.data.partInscription)})`} strong />
              <Text style={[styles.muted, { marginTop: 6 }]}>Les emprunts non remboursés à la date de fin restent dus : ils sont reportés sur l'exercice suivant.</Text>
            </View>
          ) : <Text style={styles.muted}>Aperçu indisponible.</Text>}
        </InfoBox>
      ) : null}
      {ex ? <SessionsPanel exerciceId={ex.id} modifiable style={{ marginTop: 16 }} /> : null}
      <Panel style={{ marginTop: 16 }}>
        <PanelHeading title="Historique des exercices" subtitle="Touchez un exercice pour voir ses sessions." />
        <AsyncContent isLoading={list.isLoading} error={list.error} onRetry={() => list.refetch()} isEmpty={rows.length === 0} emptyTitle="Aucun exercice">
          <DataTable<Exercice>
            rows={rows} keyOf={(e) => e.id} onRowPress={setVu}
            columns={[
              { key: "o", title: "Ouverture", flex: 1, render: (e) => date(e.dateOuverture) },
              { key: "p", title: "Fin prévue", flex: 1, render: (e) => date(e.dateFinPrevue) },
              { key: "f", title: "Fermeture", flex: 1, render: (e) => date(e.dateFermeture) },
              { key: "s", title: "Statut", flex: 1, render: (e) => <Badge label={e.statut === "en cours" ? "En cours" : e.statut === "ferme" ? "Clôturé" : e.statut} tone={e.statut === "en cours" ? "good" : "neutral"} /> },
            ]}
          />
        </AsyncContent>
      </Panel>
      {vu ? (
        <Modal visible title={`Exercice du ${date(vu.dateOuverture)}`} onClose={() => setVu(null)}>
          <KeyValue label="Fin prévue" value={date(vu.dateFinPrevue)} />
          <KeyValue label="Fermeture" value={vu.dateFermeture ? date(vu.dateFermeture) : "En cours"} />
          <SessionsPanel exerciceId={vu.id} modifiable={false} style={{ marginTop: 12 }} />
        </Modal>
      ) : null}
      {form ? <OuvertureForm onClose={() => setForm(false)} onSubmit={(p) => {
        setForm(false);
        op.ask({
          title: "Ouvrir un nouvel exercice", confirmLabel: "Ouvrir l'exercice",
          message: "Les paramètres sont fixés pour la durée de l'exercice. Il se clôturera de lui-même à la date de fin.",
          details: [
            { label: "Début", value: date(p.dateDebut) }, { label: "Fin (clôture automatique)", value: date(p.dateFin) },
            { label: "Réunions", value: `le ${p.jourSession} de chaque mois à ${p.heureSession} h${p.lieu ? ` · ${p.lieu}` : ""}` },
          ],
          run: () => exercicesApi.ouvrir(p),
          success: "Exercice ouvert", successMessage: "Les sessions mensuelles ont été créées.",
        });
      }} /> : null}
      {param && ex ? <OuvertureForm debutFixe={ex.dateOuverture.slice(0, 10)} onClose={() => setParam(false)} onSubmit={(p) => {
        setParam(false);
        op.ask({
          title: "Fixer la date de fin de l'exercice", confirmLabel: "Enregistrer",
          message: "Cette date ne pourra plus être modifiée : l'exercice se clôturera de lui-même ce jour-là.",
          details: [{ label: "Fin (clôture automatique)", value: date(p.dateFin) },
            { label: "Réunions", value: `le ${p.jourSession} de chaque mois à ${p.heureSession} h${p.lieu ? ` · ${p.lieu}` : ""}` }],
          run: () => exercicesApi.parametrer({ dateFin: p.dateFin, jourSession: p.jourSession, heureSession: p.heureSession, lieu: p.lieu }),
          success: "Exercice paramétré", successMessage: "Les sessions mensuelles ont été créées.",
        });
      }} /> : null}
      {op.element}
    </Page>
  );
}

const OuvertureForm: React.FC<{ debutFixe?: string; onClose: () => void; onSubmit: (p: Required<Omit<OuvertureExercice, "lieu">> & { lieu?: string }) => void }> = ({ debutFixe, onClose, onSubmit }) => {
  const today = new Date();
  const base = debutFixe ? new Date(`${debutFixe}T00:00:00`) : today;
  const inAYear = new Date(base.getFullYear() + 1, base.getMonth(), base.getDate() - 1);
  const [debut, setDebut] = useState(debutFixe ?? iso(today));
  const [fin, setFin] = useState(iso(inAYear));
  const [jour, setJour] = useState(String(today.getDate()));
  const [heure, setHeure] = useState("10");
  const [lieu, setLieu] = useState("");
  const [err, setErr] = useState<string | null>(null);
  const submit = () => {
    if (!ISO_RE.test(debut) || !ISO_RE.test(fin)) return setErr("Dates au format AAAA-MM-JJ.");
    if (fin <= debut) return setErr("La date de fin doit être après la date de début.");
    const j = Number(jour), h = Number(heure);
    if (!Number.isInteger(j) || j < 1 || j > 31) return setErr("Jour des réunions : de 1 à 31.");
    if (!Number.isInteger(h) || h < 0 || h > 23) return setErr("Heure des réunions : de 0 à 23.");
    onSubmit({ dateDebut: debut, dateFin: fin, jourSession: j, heureSession: h, lieu: lieu.trim() || undefined });
  };
  return (
    <Modal visible title={debutFixe ? "Date de fin et réunions" : "Nouvel exercice"} onClose={onClose}>
      <Text style={styles.muted}>Fixez la période de l'exercice (12 mois par défaut) et le rythme des réunions. L'exercice se clôturera de lui-même à la date de fin.</Text>
      {debutFixe ? null : <TextField label="Date de début (AAAA-MM-JJ)" required value={debut} onChangeText={setDebut} placeholder="2027-01-01" />}
      <TextField label="Date de fin (AAAA-MM-JJ)" required value={fin} onChangeText={setFin} placeholder="2027-12-31" />
      <TextField label="Jour des réunions dans le mois (1 à 31)" keyboardType="numeric" value={jour} onChangeText={setJour} />
      <TextField label="Heure des réunions (0 à 23)" keyboardType="numeric" value={heure} onChangeText={setHeure} />
      <TextField label="Lieu habituel (facultatif)" value={lieu} onChangeText={setLieu} error={err} />
      <Button title="Vérifier" iconRight="arrow-up-right" onPress={submit} fullWidth style={{ marginTop: 22 }} />
    </Modal>
  );
};

const styles = StyleSheet.create({ muted: { ...TYPOGRAPHY.small, color: COLORS.mutedForeground } });
