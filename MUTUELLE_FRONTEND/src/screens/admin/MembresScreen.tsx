import React, { useMemo, useState } from "react";
import { StyleSheet, Text, View } from "react-native";
import { useQuery } from "@tanstack/react-query";
import {
  AsyncContent, Badge, Button, DataTable, ExportButtons, InfoBox, KeyValue, MemberCell, Modal, Panel, ScreenHeader, SearchField,
  Segmented, TextField, toneForEtat,
} from "../../components/ui";
import { Page } from "../../components/layout/Page";
import { COLORS, TYPOGRAPHY } from "../../theme/tokens";
import { membresApi } from "../../services/api";
import { useMembres, useOperation } from "../common";
import { useSession } from "../../session/SessionContext";
import type { Membre } from "../../types";
import { amount, date, etatLabel, fcfa, fullName } from "../../utils/format";

/**
 * Membres (L2) : GET /api/membres, GET /api/membres/{id}, /dettes, /solde-total ;
 * POST /api/membres, PUT /api/membres/{id}, PATCH /desactiver|/reactiver (Secrétaire générale).
 */
export default function MembresScreen({ breadcrumb }: { breadcrumb: string[] }) {
  const { isReadOnly } = useSession();
  const membres = useMembres();
  const [query, setQuery] = useState("");
  const [etat, setEtat] = useState("");
  const [detail, setDetail] = useState<Membre | null>(null);
  const [form, setForm] = useState<null | { mode: "create" | "edit"; m?: Membre }>(null);
  const op = useOperation();
  const [credentials, setCredentials] = useState<Membre | null>(null);

  const etats = useMemo(() => [...new Set((membres.data ?? []).map((m) => m.etat).filter(Boolean) as string[])].sort(), [membres.data]);
  const rows = (membres.data ?? []).filter((m) =>
    `${fullName(m)} ${m.couriel} ${m.telephone}`.toLocaleLowerCase("fr").includes(query.toLocaleLowerCase("fr")) &&
    (!etat || (etat === "__desactives" ? m.actif === false : m.etat === etat)),
  ).sort((a, b) => fullName(a).localeCompare(fullName(b), "fr"));

  return (
    <Page>
      <ScreenHeader variant="stack" breadcrumb={breadcrumb} eyebrow="NOTRE COMMUNAUTÉ" title="Membres"
        subtitle="Retrouvez et consultez les membres de votre mutuelle."
        actions={<>
          <ExportButtons type="membres" />
          {!isReadOnly ? <Button title="Ajouter un membre" icon="plus" onPress={() => setForm({ mode: "create" })} /> : null}
        </>} />
      <Panel>
        <View style={styles.filters}>
          <SearchField value={query} onChange={setQuery} placeholder="Rechercher un membre…" />
          <Segmented value={etat} onChange={setEtat} options={[{ value: "", label: "Tous" }, ...etats.map((e) => ({ value: e, label: etatLabel(e) })), { value: "__desactives", label: "Désactivés" }]} />
        </View>
        <AsyncContent isLoading={membres.isLoading} error={membres.error} onRetry={() => membres.refetch()} isEmpty={rows.length === 0}
          emptyTitle="Aucun membre ne correspond à votre recherche.">
          <DataTable<Membre>
            rows={rows}
            keyOf={(m) => m.id}
            onRowPress={setDetail}
            columns={[
              { key: "n", title: "Membre", flex: 2.2, render: (m) => <MemberCell first={m.prenom} last={m.nom} sub={m.couriel} id={m.id} /> },
              { key: "e", title: "Épargne (FCFA)", flex: 1.1, align: "right", render: (m) => amount(m.epargne) },
              { key: "s", title: "Statut", flex: 1.1, render: (m) => <Badge label={etatLabel(m.etat)} tone={toneForEtat(m.etat)} /> },
              { key: "a", title: "Compte", flex: 0.9, render: (m) => <Badge label={m.actif === false ? "Désactivé" : "Actif"} tone={m.actif === false ? "inactive" : "good"} /> },
            ]}
          />
          <Text style={styles.count}>{rows.length} membre(s) affiché(s) sur {membres.data?.length ?? 0}</Text>
        </AsyncContent>
      </Panel>

      {detail ? <MemberDetail membre={detail} onClose={() => setDetail(null)} onEdit={() => { setForm({ mode: "edit", m: detail }); setDetail(null); }}
        onToggle={() => {
          const m = detail; setDetail(null);
          const off = m.actif !== false;
          op.ask({
            title: off ? "Désactiver le membre" : "Réactiver le membre",
            message: off ? "Le compte sera désactivé ; l'historique financier est conservé. Impossible si le membre a encore une dette ou une demande en cours." : "Le compte du membre sera réactivé.",
            details: [{ label: "Membre", value: fullName(m) }], destructive: off,
            run: () => (off ? membresApi.desactiver(m.id) : membresApi.reactiver(m.id)),
            success: off ? "Membre désactivé" : "Membre réactivé",
          });
        }} readOnly={isReadOnly} /> : null}

      {form ? <MemberForm mode={form.mode} membre={form.m} onClose={() => setForm(null)} submit={(body) => {
        setForm(null);
        op.ask({
          title: form.mode === "create" ? "Créer le membre" : "Enregistrer les modifications",
          details: [{ label: "Nom", value: `${body.prenom} ${body.nom}` }, { label: "E-mail", value: body.couriel }, { label: "Téléphone", value: body.telephone }],
          run: () => (form.mode === "create" ? membresApi.creer(body) : membresApi.modifier(form.m!.id, { ...body, photo: form.m?.photo ?? null })),
          success: form.mode === "create" ? "Membre créé" : "Membre mis à jour",
          successMessage: form.mode === "create" ? "Le membre a été ajouté à la mutuelle." : undefined,
          onDone: form.mode === "create" ? (r) => setCredentials(r as Membre) : undefined,
        });
      }} /> : null}
      {credentials ? <CredentialsModal membre={credentials} onClose={() => setCredentials(null)} /> : null}
      {op.element}
    </Page>
  );
}

/** Identifiants générés à la création : affichés une seule fois au SG, à transmettre au membre. */
export const CredentialsModal: React.FC<{ membre: Membre; onClose: () => void }> = ({ membre, onClose }) => {
  const [copied, setCopied] = useState(false);
  const text = `Identifiant : ${membre.couriel}\nMot de passe : ${membre.motDePasseInitial ?? ""}`;
  const clipboard = (globalThis as { navigator?: { clipboard?: { writeText?: (t: string) => Promise<void> } } }).navigator?.clipboard;
  return (
    <Modal visible title="Membre créé" onClose={onClose}>
      <View style={{ gap: 12 }}>
        <Text style={[TYPOGRAPHY.body, { color: COLORS.foreground }]}>
          Transmettez ces identifiants à {fullName(membre)}. Le mot de passe ne sera plus affiché : le membre pourra le changer depuis son profil.
        </Text>
        <InfoBox>
          <View style={{ gap: 6 }}>
            <KeyValue label="Identifiant" value={membre.couriel} />
            <KeyValue label="Mot de passe" value={membre.motDePasseInitial ?? "—"} strong />
          </View>
        </InfoBox>
        <View style={{ flexDirection: "row", gap: 8, justifyContent: "flex-end", flexWrap: "wrap" }}>
          {clipboard?.writeText ? (
            <Button title={copied ? "Copié" : "Copier"} icon={copied ? "check" : "copy"} variant="secondary"
              onPress={() => { clipboard.writeText!(text).then(() => setCopied(true)).catch(() => {}); }} />
          ) : null}
          <Button title="Terminé" onPress={onClose} />
        </View>
      </View>
    </Modal>
  );
};

const MemberDetail: React.FC<{ membre: Membre; onClose: () => void; onEdit: () => void; onToggle: () => void; readOnly: boolean }> = ({ membre, onClose, onEdit, onToggle, readOnly }) => {
  const fresh = useQuery({ queryKey: ["membre", membre.id], queryFn: () => membresApi.lire(membre.id) });
  const dettes = useQuery({ queryKey: ["dettes", membre.id], queryFn: () => membresApi.dettes(membre.id), retry: 0 });
  const solde = useQuery({ queryKey: ["solde", membre.id], queryFn: () => membresApi.soldeTotal(membre.id), retry: 0 });
  const m = fresh.data ?? membre;
  const membres = useMembres();
  return (
    <Modal visible title={fullName(m)} onClose={onClose}>
      <Text style={styles.muted}>{m.couriel}</Text>
      <View style={{ flexDirection: "row", gap: 8, marginTop: 10, flexWrap: "wrap" }}>
        <Badge label={etatLabel(m.etat)} tone={toneForEtat(m.etat)} />
        <Badge label={m.actif === false ? "Compte désactivé" : "Compte actif"} tone={m.actif === false ? "inactive" : "good"} />
      </View>
      <InfoBox>
        <KeyValue label="Solde total (épargne + intérêts)" value={solde.data ? fcfa(solde.data.soldeTotal) : solde.isLoading ? "…" : "—"} strong />
        <KeyValue label="Épargne" value={fcfa(solde.data?.epargne ?? m.epargne)} />
        <KeyValue label="Intérêts" value={fcfa(solde.data?.interet ?? m.interet)} />
        <KeyValue label="Parrain" value={m.parrainId ? fullName(membres.data?.find((x) => x.id === m.parrainId)) || "Membre" : "Aucun"} />
      </InfoBox>
      <Text style={styles.section}>Dettes</Text>
      {dettes.data ? (
        <>
          <KeyValue label="Inscription" value={fcfa(dettes.data.detteInscription)} />
          <KeyValue label="Solidarité" value={fcfa(dettes.data.detteSolidarite)} />
          <KeyValue label="Renflouement" value={fcfa(dettes.data.detteRenflouement)} />
          <KeyValue label="Emprunt" value={fcfa(dettes.data.detteEmprunt)} />
          <KeyValue label="Total" value={fcfa(dettes.data.total)} strong />
        </>
      ) : <Text style={styles.muted}>{dettes.isLoading ? "Chargement…" : "Dettes indisponibles."}</Text>}
      <Text style={styles.section}>Coordonnées</Text>
      <KeyValue label="Téléphone" value={m.telephone || "—"} />
      <KeyValue label="Membre depuis" value={date(m.dateCreation)} />
      <KeyValue label="Inscription payée" value={m.inscriptionPayee ? "Oui" : "Non"} />
      <KeyValue label="Solidarité payée" value={m.solidaritePayee ? "Oui" : "Non"} />
      {!readOnly ? (
        <View style={styles.actions}>
          <Button title="Modifier" icon="edit-2" variant="secondary" onPress={onEdit} style={{ flex: 1 }} />
          <Button title={m.actif === false ? "Réactiver" : "Désactiver"} icon={m.actif === false ? "user-check" : "user-x"} variant={m.actif === false ? "primary" : "danger"} onPress={onToggle} style={{ flex: 1 }} />
        </View>
      ) : null}
    </Modal>
  );
};

const MemberForm: React.FC<{ mode: "create" | "edit"; membre?: Membre; onClose: () => void; submit: (b: { nom: string; prenom: string; couriel: string; telephone: string }) => void }> = ({ mode, membre, onClose, submit }) => {
  const [nom, setNom] = useState(membre?.nom ?? "");
  const [prenom, setPrenom] = useState(membre?.prenom ?? "");
  const [couriel, setCouriel] = useState(membre?.couriel ?? "");
  const [telephone, setTelephone] = useState(membre?.telephone ?? "");
  const [err, setErr] = useState<string | null>(null);
  const ok = () => {
    if (!nom.trim() || !prenom.trim() || !couriel.trim() || !telephone.trim()) return setErr("Tous les champs sont obligatoires.");
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(couriel.trim())) return setErr("Adresse e-mail invalide.");
    submit({ nom: nom.trim(), prenom: prenom.trim(), couriel: couriel.trim().toLowerCase(), telephone: telephone.trim() });
  };
  return (
    <Modal visible title={mode === "create" ? "Ajouter un membre" : "Modifier le membre"} onClose={onClose}>
      <Text style={styles.muted}>{mode === "create" ? "Le compte et ses identifiants de connexion seront créés." : "Modifiez les informations puis enregistrez."}</Text>
      <TextField label="Nom" value={nom} onChangeText={setNom} required />
      <TextField label="Prénom" value={prenom} onChangeText={setPrenom} required />
      <TextField label="Adresse e-mail" value={couriel} onChangeText={setCouriel} keyboardType="email-address" autoCapitalize="none" required />
      <TextField label="Téléphone" value={telephone} onChangeText={setTelephone} keyboardType="phone-pad" required error={err} />
      <Button title={mode === "create" ? "Vérifier" : "Enregistrer les modifications"} iconRight="arrow-up-right" onPress={ok} fullWidth style={{ marginTop: 22 }} />
    </Modal>
  );
};

const styles = StyleSheet.create({
  filters: { flexDirection: "row", flexWrap: "wrap", gap: 12, padding: 18, alignItems: "center", justifyContent: "space-between" },
  count: { ...TYPOGRAPHY.tiny, color: COLORS.mutedForeground, padding: 15 },
  muted: { ...TYPOGRAPHY.small, color: COLORS.mutedForeground },
  section: { ...TYPOGRAPHY.eyebrow, color: COLORS.primary, marginTop: 16, marginBottom: 2 },
  actions: { flexDirection: "row", gap: 10, marginTop: 20 },
});
