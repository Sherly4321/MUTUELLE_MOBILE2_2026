import React, { useEffect, useRef, useState } from "react";
import { Pressable, ScrollView, StyleSheet, Text, TextInput, View } from "react-native";
import { useQuery } from "@tanstack/react-query";
import { Banner, Button, Icon, Panel, PanelHeading, ScreenHeader } from "../../components/ui";
import { Page } from "../../components/layout/Page";
import { COLORS, FONTS, RADIUS, TYPOGRAPHY } from "../../theme/tokens";
import { assistantApi } from "../../services/api";
import { classifyServerError } from "../../errors/classifyServerError";
import { useSession } from "../../session/SessionContext";

type Ligne = { id: number; de: "moi" | "assistant"; texte: string };

/**
 * Assistant de la mutuelle (réunion §3.13), dans les trois espaces.
 * Le serveur répond par règles à partir des paramètres et du dossier du membre connecté.
 * Aucune clé ni service externe dans l'application.
 */
export default function AssistantScreen() {
  const { espace, user } = useSession();
  const etat = useQuery({ queryKey: ["assistant-etat"], queryFn: assistantApi.etat, retry: 0, staleTime: 5 * 60_000 });
  const [lignes, setLignes] = useState<Ligne[]>([]);
  const [texte, setTexte] = useState("");
  const [busy, setBusy] = useState(false);
  const scroll = useRef<ScrollView>(null);
  const suivant = useRef(1);
  const suggestions = etat.data?.suggestions ?? [];

  useEffect(() => { scroll.current?.scrollToEnd({ animated: true }); }, [lignes.length, busy]);

  const ajouter = (de: Ligne["de"], t: string) => setLignes((l) => [...l, { id: suivant.current++, de, texte: t }]);

  const envoyer = async (question?: string) => {
    const q = (question ?? texte).trim();
    if (!q || busy) return;
    setTexte("");
    ajouter("moi", q);
    setBusy(true);
    try {
      const r = await assistantApi.demander(q, user?.membreId);
      ajouter("assistant", r.reponse);
    } catch (e) {
      const c = classifyServerError(e);
      ajouter("assistant", c.kind === "outage" ? "Je ne parviens pas à joindre la mutuelle. Vérifiez votre connexion puis réessayez." : c.message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <Page>
      <ScreenHeader breadcrumb={[espace === "membre" ? "Espace membre" : espace === "dashboard" ? "Tableau de bord" : "Espace administration", "Assistant"]}
        eyebrow="ASSISTANT DE LA MUTUELLE" title="Assistant" subtitle="Posez vos questions sur la mutuelle, vos cotisations et vos opérations." />
      <Banner icon="message-circle" title="Une question sur la mutuelle ?" text="L'assistant répond à partir des règles de la mutuelle et de votre dossier." />
      <Panel style={{ marginTop: 16 }}>
        <PanelHeading title="Conversation" subtitle={etat.data?.disponible ? "En ligne" : etat.isLoading ? "Connexion…" : "Hors ligne"} />
        <ScrollView ref={scroll} style={styles.thread} contentContainerStyle={{ padding: 14, gap: 10 }}>
          {lignes.length === 0 ? (
            <View style={styles.bienvenue}>
              <Icon name="message-circle" size={22} color={COLORS.primary} />
              <Text style={styles.bienvenueText}>Bonjour {user?.firstName ?? ""} ! Choisissez une question ou écrivez la vôtre.</Text>
            </View>
          ) : null}
          {lignes.map((l) => (
            <View key={l.id} style={[styles.row, l.de === "moi" && { justifyContent: "flex-end" }]}>
              <View style={[styles.bubble, l.de === "moi" ? styles.mine : styles.theirs]}>
                <Text style={[styles.text, l.de === "moi" && { color: COLORS.primaryForeground }]}>{l.texte}</Text>
              </View>
            </View>
          ))}
          {busy ? <Text style={styles.typing}>L'assistant écrit…</Text> : null}
        </ScrollView>
        {suggestions.length ? (
          <View style={styles.chips}>
            {suggestions.map((s) => (
              <Pressable key={s} onPress={() => envoyer(s)} style={styles.chip} accessibilityRole="button" disabled={busy}>
                <Text style={styles.chipText}>{s}</Text>
              </Pressable>
            ))}
          </View>
        ) : null}
        <View style={styles.composer}>
          <TextInput value={texte} onChangeText={setTexte} placeholder="Ex. : quel est le montant de la solidarité ?" maxLength={500}
            style={styles.input} placeholderTextColor={COLORS.mutedForeground} onSubmitEditing={() => envoyer()} returnKeyType="send" />
          <Button title="Envoyer" icon="send" onPress={() => envoyer()} loading={busy} disabled={!texte.trim()} />
        </View>
      </Panel>
    </Page>
  );
}

const styles = StyleSheet.create({
  thread: { maxHeight: 460, minHeight: 200, backgroundColor: COLORS.background },
  bienvenue: { flexDirection: "row", gap: 10, alignItems: "center", padding: 12, borderRadius: RADIUS.lg, backgroundColor: COLORS.secondary },
  bienvenueText: { ...TYPOGRAPHY.body, color: COLORS.foreground, flex: 1 },
  row: { flexDirection: "row" },
  bubble: { maxWidth: "85%", borderRadius: RADIUS.xl, paddingHorizontal: 13, paddingVertical: 9 },
  mine: { backgroundColor: COLORS.primary, borderBottomRightRadius: RADIUS.sm },
  theirs: { backgroundColor: COLORS.card, borderWidth: 1, borderColor: COLORS.border, borderBottomLeftRadius: RADIUS.sm },
  text: { ...TYPOGRAPHY.body, color: COLORS.foreground },
  typing: { ...TYPOGRAPHY.small, color: COLORS.mutedForeground, fontStyle: "italic" },
  chips: { flexDirection: "row", flexWrap: "wrap", gap: 8, paddingHorizontal: 14, paddingTop: 12 },
  chip: { borderWidth: 1, borderColor: COLORS.border, borderRadius: RADIUS.full, paddingHorizontal: 12, paddingVertical: 7, backgroundColor: COLORS.card },
  chipText: { fontFamily: FONTS.medium, fontSize: 12, color: COLORS.primary },
  composer: { flexDirection: "row", gap: 10, alignItems: "center", padding: 14 },
  input: { flex: 1, minHeight: 44, borderWidth: 1, borderColor: COLORS.border, borderRadius: RADIUS.md, paddingHorizontal: 12, fontFamily: FONTS.regular, fontSize: 14, color: COLORS.foreground, backgroundColor: COLORS.card },
});
