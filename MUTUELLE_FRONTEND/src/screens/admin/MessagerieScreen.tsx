import React, { useEffect, useRef, useState } from "react";
import { ScrollView, StyleSheet, Text, TextInput, View } from "react-native";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { AsyncContent, Button, Panel, PanelHeading, ScreenHeader } from "../../components/ui";
import { Page } from "../../components/layout/Page";
import { COLORS, FONTS, RADIUS, TYPOGRAPHY } from "../../theme/tokens";
import { messagerieApi } from "../../services/api";
import { useServerError } from "../../components/ui";
import { useSession } from "../../session/SessionContext";
import type { MessageBureau } from "../../types";
import { dateTime } from "../../utils/format";

const POSTE_LABELS: Record<string, string> = {
  SECRETAIRE_GENERAL: "Secrétaire générale",
  PRESIDENT: "Président",
  TRESORIER: "Trésorier",
  COMMISSAIRE_AUX_COMPTES: "Commissaire aux comptes",
};
const MAX = 2000;

/**
 * Messagerie du bureau (réunion §3.12) : les membres du bureau échangent à distance,
 * pour éviter certains déplacements. Relue toutes les 5 secondes.
 */
export default function MessagerieScreen({ breadcrumb }: { breadcrumb: string[] }) {
  const { user } = useSession();
  const qc = useQueryClient();
  const { showError, errorElement } = useServerError();
  const list = useQuery({ queryKey: ["messages-bureau"], queryFn: () => messagerieApi.lister(), refetchInterval: 5000 });
  const [texte, setTexte] = useState("");
  const [sending, setSending] = useState(false);
  const scroll = useRef<ScrollView>(null);
  const rows = list.data ?? [];
  const posteId = user && user.role !== "MB" ? user.id : undefined;

  useEffect(() => { scroll.current?.scrollToEnd({ animated: false }); }, [rows.length]);

  const envoyer = async () => {
    const contenu = texte.trim();
    if (!contenu || !posteId) return;
    setSending(true);
    try {
      await messagerieApi.envoyer(posteId, contenu);
      setTexte("");
      await qc.invalidateQueries({ queryKey: ["messages-bureau"] });
    } catch (e) {
      showError(e, "Envoi impossible");
    } finally {
      setSending(false);
    }
  };

  return (
    <Page>
      <ScreenHeader variant="stack" breadcrumb={breadcrumb} eyebrow="BUREAU" title="Messagerie du bureau"
        subtitle="Échangez avec les autres membres du bureau sans vous déplacer." />
      <Panel>
        <PanelHeading title="Conversation" subtitle={`${rows.length} message(s)`} />
        <AsyncContent isLoading={list.isLoading} error={list.error} onRetry={() => list.refetch()} isEmpty={false}>
          <ScrollView ref={scroll} style={styles.thread} contentContainerStyle={{ padding: 14, gap: 10 }}>
            {rows.length === 0 ? <Text style={styles.empty}>Aucun message pour le moment. Écrivez le premier !</Text> : null}
            {rows.map((m) => <Bubble key={m.id} m={m} mine={m.posteId === posteId} />)}
          </ScrollView>
        </AsyncContent>
        <View style={styles.composer}>
          <TextInput value={texte} onChangeText={setTexte} placeholder={posteId ? "Votre message…" : "Réservé aux membres du bureau"}
            editable={!!posteId} multiline maxLength={MAX} style={styles.input} placeholderTextColor={COLORS.mutedForeground}
            onKeyPress={(e) => {
              const ev = e.nativeEvent as { key?: string; shiftKey?: boolean };
              if (ev.key === "Enter" && !ev.shiftKey) { (e as unknown as { preventDefault?: () => void }).preventDefault?.(); envoyer(); }
            }} />
          <Button title="Envoyer" icon="send" onPress={envoyer} loading={sending} disabled={!posteId || !texte.trim()} />
        </View>
      </Panel>
      {errorElement}
    </Page>
  );
}

const Bubble: React.FC<{ m: MessageBureau; mine: boolean }> = ({ m, mine }) => (
  <View style={[styles.bubbleRow, mine && { justifyContent: "flex-end" }]}>
    <View style={[styles.bubble, mine ? styles.mine : styles.theirs]}>
      {!mine ? <Text style={styles.author}>{m.auteurNom ?? "Membre du bureau"} · {POSTE_LABELS[m.auteurPoste ?? ""] ?? m.auteurPoste}</Text> : null}
      <Text style={[styles.text, mine && { color: COLORS.primaryForeground }]}>{m.contenu}</Text>
      <Text style={[styles.date, mine && { color: COLORS.primaryForeground, opacity: 0.8 }]}>{dateTime(m.dateEnvoi)}</Text>
    </View>
  </View>
);

const styles = StyleSheet.create({
  thread: { maxHeight: 480, minHeight: 220, backgroundColor: COLORS.background },
  empty: { ...TYPOGRAPHY.small, color: COLORS.mutedForeground, textAlign: "center", paddingVertical: 30 },
  bubbleRow: { flexDirection: "row" },
  bubble: { maxWidth: "80%", borderRadius: RADIUS.xl, paddingHorizontal: 13, paddingVertical: 9 },
  mine: { backgroundColor: COLORS.primary, borderBottomRightRadius: RADIUS.sm },
  theirs: { backgroundColor: COLORS.card, borderWidth: 1, borderColor: COLORS.border, borderBottomLeftRadius: RADIUS.sm },
  author: { fontFamily: FONTS.semibold, fontSize: 11, color: COLORS.primary, marginBottom: 3 },
  text: { ...TYPOGRAPHY.body, color: COLORS.foreground },
  date: { fontFamily: FONTS.regular, fontSize: 10, color: COLORS.mutedForeground, marginTop: 4, alignSelf: "flex-end" },
  composer: { flexDirection: "row", gap: 10, alignItems: "flex-end", padding: 14, borderTopWidth: 1, borderColor: COLORS.border },
  input: { flex: 1, minHeight: 44, maxHeight: 140, borderWidth: 1, borderColor: COLORS.border, borderRadius: RADIUS.md, paddingHorizontal: 12, paddingVertical: 10, fontFamily: FONTS.regular, fontSize: 14, color: COLORS.foreground, backgroundColor: COLORS.card },
});
