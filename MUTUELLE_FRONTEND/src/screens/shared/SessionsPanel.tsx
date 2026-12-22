import React, { useState } from "react";
import { StyleSheet, Text, View } from "react-native";
import { useQuery } from "@tanstack/react-query";
import { AsyncContent, Badge, BadgeTone, Button, DataTable, KeyValue, Modal, Panel, PanelHeading, Segmented, TextField } from "../../components/ui";
import { COLORS, TYPOGRAPHY } from "../../theme/tokens";
import { sessionsApi } from "../../services/api";
import { useOperation } from "../common";
import type { SessionReunion, StatutSession } from "../../types";
import { dateTime } from "../../utils/format";

export const STATUT_SESSION: Record<StatutSession, { label: string; tone: BadgeTone }> = {
  PREVUE: { label: "Prévue", tone: "info" },
  TENUE: { label: "Tenue", tone: "good" },
  ANNULEE: { label: "Annulée", tone: "inactive" },
};

const pad = (n: number) => String(n).padStart(2, "0");
/** « 2027-03-15T16:00 » pour la saisie. */
const versSaisie = (iso: string) => {
  const d = new Date(iso);
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
};
const SAISIE_RE = /^\d{4}-\d{2}-\d{2}(T\d{2}:\d{2})?$/;

/**
 * Sessions (réunions mensuelles) d'un exercice — lot 11. GET /api/sessions?exerciceId= ;
 * la secrétaire générale modifie date, lieu, notes et état, ou ajoute une réunion (exercice en cours).
 * Les sessions d'un exercice clôturé font partie de l'historique : lecture seule.
 */
export const SessionsPanel: React.FC<{ exerciceId?: string; modifiable: boolean; style?: object; onPick?: (s: SessionReunion) => void }> = ({ exerciceId, modifiable, style, onPick }) => {
  const q = useQuery({ queryKey: ["sessions", exerciceId ?? "en-cours"], queryFn: () => sessionsApi.lister(exerciceId) });
  const op = useOperation();
  const [sel, setSel] = useState<SessionReunion | null>(null);
  const [ajout, setAjout] = useState(false);
  const rows = q.data ?? [];
  const peutEcrire = modifiable && op.canWrite;
  const prochaine = rows.find((s) => s.statut === "PREVUE" && new Date(s.dateSession).getTime() >= Date.now());

  return (
    <Panel style={style}>
      <PanelHeading title="Sessions" subtitle={prochaine ? `Prochaine réunion : n° ${prochaine.numero}, le ${dateTime(prochaine.dateSession)}` : `${rows.length} session(s)`}
        right={peutEcrire ? <Button title="Ajouter une réunion" icon="plus" size="sm" variant="secondary" onPress={() => setAjout(true)} /> : undefined} />
      <AsyncContent isLoading={q.isLoading} error={q.error} onRetry={() => q.refetch()} isEmpty={rows.length === 0}
        emptyTitle="Aucune session" emptyMessage="Les sessions sont créées à l'ouverture de l'exercice.">
        <DataTable<SessionReunion>
          rows={rows} keyOf={(s) => s.id} onRowPress={(s) => (onPick ? onPick(s) : setSel(s))}
          columns={[
            { key: "n", title: "N°", flex: 0.4, render: (s) => String(s.numero) },
            { key: "d", title: "Date", flex: 1.4, render: (s) => dateTime(s.dateSession) },
            { key: "l", title: "Lieu", flex: 1.4, render: (s) => s.lieu ?? "—" },
            { key: "s", title: "État", flex: 0.9, render: (s) => <Badge label={STATUT_SESSION[s.statut].label} tone={STATUT_SESSION[s.statut].tone} /> },
          ]}
        />
      </AsyncContent>
      {sel ? <SessionForm session={sel} modifiable={peutEcrire} onClose={() => setSel(null)} onSubmit={(body) => {
        const s = sel; setSel(null);
        op.ask({ title: `Modifier la session n° ${s.numero}`, confirmLabel: "Enregistrer",
          details: [{ label: "Date", value: body.date ? dateTime(body.date) : dateTime(s.dateSession) }, { label: "Lieu", value: body.lieu || "—" }, { label: "État", value: STATUT_SESSION[(body.statut as StatutSession) ?? s.statut].label }],
          run: () => sessionsApi.modifier(s.id, body), success: "Session modifiée" });
      }} /> : null}
      {ajout ? <SessionForm modifiable onClose={() => setAjout(false)} onSubmit={(body) => {
        setAjout(false);
        op.ask({ title: "Ajouter une réunion", confirmLabel: "Ajouter", details: [{ label: "Date", value: dateTime(body.date ?? "") }, { label: "Lieu", value: body.lieu || "—" }],
          run: () => sessionsApi.ajouter({ date: body.date!, lieu: body.lieu, notes: body.notes }), success: "Réunion ajoutée" });
      }} /> : null}
      {op.element}
    </Panel>
  );
};

const SessionForm: React.FC<{
  session?: SessionReunion; modifiable: boolean; onClose: () => void;
  onSubmit: (b: { date?: string; lieu?: string; notes?: string; statut?: string }) => void;
}> = ({ session, modifiable, onClose, onSubmit }) => {
  const [date, setDate] = useState(session ? versSaisie(session.dateSession) : "");
  const [lieu, setLieu] = useState(session?.lieu ?? "");
  const [notes, setNotes] = useState(session?.notes ?? "");
  const [statut, setStatut] = useState<StatutSession>(session?.statut ?? "PREVUE");
  const [err, setErr] = useState<string | null>(null);
  const submit = () => {
    if (!SAISIE_RE.test(date)) return setErr("Date au format AAAA-MM-JJ ou AAAA-MM-JJTHH:MM.");
    onSubmit({ date, lieu, notes, statut: session ? statut : undefined });
  };
  if (!modifiable && session) {
    return (
      <Modal visible title={`Session n° ${session.numero}`} onClose={onClose}>
        <KeyValue label="Date" value={dateTime(session.dateSession)} />
        <KeyValue label="Lieu" value={session.lieu ?? "—"} />
        <KeyValue label="État" value={STATUT_SESSION[session.statut].label} />
        {session.notes ? <Text style={[styles.muted, { marginTop: 10 }]}>{session.notes}</Text> : null}
      </Modal>
    );
  }
  return (
    <Modal visible title={session ? `Session n° ${session.numero}` : "Nouvelle réunion"} onClose={onClose}>
      <TextField label="Date et heure (AAAA-MM-JJTHH:MM)" value={date} onChangeText={setDate} placeholder="2027-03-15T16:00" error={err} />
      <TextField label="Lieu" value={lieu} onChangeText={setLieu} placeholder="Ex. salle de réunion" />
      <TextField label="Notes" value={notes} onChangeText={setNotes} multiline placeholder="Ordre du jour, décisions…" />
      {session ? (
        <View style={{ marginTop: 6 }}>
          <Text style={styles.label}>État</Text>
          <Segmented value={statut} onChange={(v) => setStatut(v as StatutSession)}
            options={(Object.keys(STATUT_SESSION) as StatutSession[]).map((k) => ({ value: k, label: STATUT_SESSION[k].label }))} />
        </View>
      ) : null}
      <Button title="Vérifier" iconRight="arrow-up-right" onPress={submit} fullWidth style={{ marginTop: 22 }} />
    </Modal>
  );
};

const styles = StyleSheet.create({
  muted: { ...TYPOGRAPHY.small, color: COLORS.mutedForeground },
  label: { ...TYPOGRAPHY.smallMedium, color: COLORS.foreground, marginBottom: 6 },
});
