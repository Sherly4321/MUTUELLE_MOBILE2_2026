import React, { useState } from "react";
import { StyleSheet, Text, View } from "react-native";
import { useQuery } from "@tanstack/react-query";
import { Avatar, Badge, Button, ConfirmDialog, InfoBox, KeyValue, Modal, Panel, PanelHeading, ScreenHeader, TextField } from "../../components/ui";
import { AppearancePanel } from "./AppearancePanel";
import { Page } from "../../components/layout/Page";
import { COLORS, TYPOGRAPHY } from "../../theme/tokens";
import { useResponsive } from "../../theme/useResponsive";
import { membresApi } from "../../services/api";
import { ROLE_LABELS, useSession } from "../../session/SessionContext";
import { useOperation } from "../common";
import { date } from "../../utils/format";

/**
 * Profil : identité ; pour le membre, mot de passe (POST /api/membres/{id}/modifier-mot-de-passe)
 * et changement d'adresse en deux temps (POST /couriel/demande puis /couriel/confirmer) ;
 * déconnexion confirmée par ConfirmDialog.
 */
export default function ProfileScreen() {
  const { user, isReadOnly, deconnecter } = useSession();
  const { twoColumns } = useResponsive();
  const [logout, setLogout] = useState(false);
  const [pwd, setPwd] = useState(false);
  const [mail, setMail] = useState<null | "demande" | "code">(null);
  const op = useOperation();
  const membreId = user?.membreId ?? "";
  const me = useQuery({ queryKey: ["membre", membreId], queryFn: () => membresApi.lire(membreId), enabled: !!membreId });
  if (!user) return null;
  const isMember = user.role === "MB";

  return (
    <Page>
      <ScreenHeader breadcrumb={[isMember ? "Espace membre" : isReadOnly ? "Tableau de bord" : "Espace administration", "Profil"]} eyebrow="MON COMPTE" title="Profil" subtitle="Vos informations et la sécurité de votre compte." />
      <View style={[styles.row, !twoColumns && { flexDirection: "column" }]}>
        <Panel padded style={twoColumns ? { flex: 1, minWidth: 0 } : styles.stacked}>
          <View style={styles.id}>
            <Avatar first={user.firstName} last={user.displayName.split(" ").slice(-1)[0]} size={56} />
            <View style={{ flex: 1 }}>
              <Text style={TYPOGRAPHY.h2}>{user.displayName}</Text>
              <Text style={styles.muted}>{user.login}</Text>
              <View style={{ marginTop: 8 }}><Badge label={ROLE_LABELS[user.role]} tone={isReadOnly ? "info" : "good"} /></View>
            </View>
          </View>
          {me.data ? (
            <View style={{ marginTop: 16 }}>
              <KeyValue label="Téléphone" value={me.data.telephone || "—"} />
              <KeyValue label="Adresse e-mail" value={me.data.couriel} />
              {me.data.courielEnAttente ? <KeyValue label="Adresse en attente de confirmation" value={me.data.courielEnAttente} /> : null}
              <KeyValue label="Membre depuis" value={date(me.data.dateCreation)} />
            </View>
          ) : null}
          <Button title="Se déconnecter" icon="log-out" variant="danger" onPress={() => setLogout(true)} fullWidth style={{ marginTop: 22 }} />
        </Panel>
        <Panel style={twoColumns ? { flex: 1.3, minWidth: 0 } : styles.stacked}>
          <PanelHeading title="Sécurité et coordonnées" subtitle={isMember ? "Modifiez vos accès." : "Compte de poste."} />
          <View style={{ paddingHorizontal: 21, paddingBottom: 21 }}>
            {isMember ? (
              <>
                <Button title="Modifier mon mot de passe" icon="key" variant="secondary" onPress={() => setPwd(true)} fullWidth />
                <Button title="Changer mon adresse e-mail" icon="mail" variant="secondary" onPress={() => setMail("demande")} fullWidth style={{ marginTop: 10 }} />
                {me.data?.courielEnAttente ? <Button title="Saisir le code de confirmation" icon="check-circle" onPress={() => setMail("code")} fullWidth style={{ marginTop: 10 }} /> : null}
              </>
            ) : (
              <InfoBox>Les identifiants des postes (Secrétaire générale, Président) sont gérés par l'administration de la mutuelle.</InfoBox>
            )}
          </View>
        </Panel>
      </View>
      <AppearancePanel style={{ marginTop: 16 }} />

      <ConfirmDialog visible={logout} title="Se déconnecter ?" message="Vous devrez saisir à nouveau vos identifiants." confirmLabel="Se déconnecter" destructive
        onCancel={() => setLogout(false)} onConfirm={() => { setLogout(false); deconnecter(); }} />

      {pwd ? <PasswordForm onClose={() => setPwd(false)} onSubmit={(ancien, nouveau) => {
        setPwd(false);
        op.ask({ title: "Modifier le mot de passe", message: "Votre mot de passe actuel est vérifié avant le changement.", run: () => membresApi.modifierMotDePasse(membreId, ancien, nouveau), success: "Mot de passe modifié" });
      }} /> : null}
      {mail === "demande" ? <SingleField title="Changer mon adresse e-mail" label="Nouvelle adresse e-mail" hint="Un code de confirmation vous sera envoyé." keyboard="email-address"
        onClose={() => setMail(null)} onSubmit={(v) => { setMail(null);
          op.ask({ title: "Demander le changement d'adresse", details: [{ label: "Nouvelle adresse", value: v }], run: () => membresApi.demanderCouriel(membreId, v.toLowerCase()),
            success: "Demande enregistrée", successMessage: "Saisissez ensuite le code de confirmation reçu." }); }} /> : null}
      {mail === "code" ? <SingleField title="Confirmer la nouvelle adresse" label="Code de confirmation" hint="Saisissez le code reçu pour confirmer la nouvelle adresse."
        onClose={() => setMail(null)} onSubmit={(v) => { setMail(null);
          op.ask({ title: "Confirmer l'adresse", run: () => membresApi.confirmerCouriel(membreId, v), success: "Adresse e-mail confirmée" }); }} /> : null}
      {op.element}
    </Page>
  );
}

const PasswordForm: React.FC<{ onClose: () => void; onSubmit: (a: string, n: string) => void }> = ({ onClose, onSubmit }) => {
  const [a, setA] = useState(""); const [n, setN] = useState(""); const [c, setC] = useState(""); const [err, setErr] = useState<string | null>(null);
  return (
    <Modal visible title="Modifier mon mot de passe" onClose={onClose}>
      <TextField label="Mot de passe actuel" value={a} onChangeText={setA} secureTextEntry />
      <TextField label="Nouveau mot de passe" value={n} onChangeText={setN} secureTextEntry />
      <TextField label="Confirmer le nouveau mot de passe" value={c} onChangeText={setC} secureTextEntry error={err} />
      <Button title="Vérifier" iconRight="arrow-up-right" fullWidth style={{ marginTop: 22 }} onPress={() => {
        if (!a || !n) return setErr("Tous les champs sont obligatoires.");
        if (n.length < 6) return setErr("Au moins 6 caractères.");
        if (n !== c) return setErr("Les deux mots de passe ne correspondent pas.");
        onSubmit(a, n);
      }} />
    </Modal>
  );
};

const SingleField: React.FC<{ title: string; label: string; hint?: string; keyboard?: "email-address" | "default"; onClose: () => void; onSubmit: (v: string) => void }> = ({ title, label, hint, keyboard = "default", onClose, onSubmit }) => {
  const [v, setV] = useState(""); const [err, setErr] = useState<string | null>(null);
  return (
    <Modal visible title={title} onClose={onClose}>
      {hint ? <Text style={styles.muted}>{hint}</Text> : null}
      <TextField label={label} value={v} onChangeText={setV} keyboardType={keyboard} autoCapitalize="none" error={err} />
      <Button title="Vérifier" iconRight="arrow-up-right" fullWidth style={{ marginTop: 22 }} onPress={() => (v.trim() ? onSubmit(v.trim()) : setErr("Champ obligatoire."))} />
    </Modal>
  );
};

const styles = StyleSheet.create({
  // Téléphone : carte empilée, sans flex, pour qu'elle prenne toute la hauteur de son contenu.
  stacked: { width: "100%", flexShrink: 0 },
  row: { flexDirection: "row", gap: 16, alignItems: "flex-start" },
  id: { flexDirection: "row", gap: 14, alignItems: "center" },
  muted: { ...TYPOGRAPHY.small, color: COLORS.mutedForeground },
});
