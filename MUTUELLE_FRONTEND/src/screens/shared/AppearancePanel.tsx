import React, { useState } from "react";
import { Pressable, StyleSheet, Text, TextInput, View } from "react-native";
import { Button, Icon, Panel, PanelHeading } from "../../components/ui";
import { COLORS, FONTS, RADIUS, TYPOGRAPHY } from "../../theme/tokens";
import { PALETTES, Palette, ThemeChoice, ThemeId, contrast, isHex, paletteFor } from "../../theme/palettes";
import { currentTheme, saveTheme } from "../../theme/themeStore";
import { useSession } from "../../session/SessionContext";

const SWATCHES = ["#B85A1C", "#E73E01", "#C2410C", "#B45309", "#1F5FA8", "#1E6048", "#6D28D9", "#BE185D", "#0F766E"];

/**
 * Apparence de la mutuelle (lot 10) : choisie par la secrétaire générale, appliquée à tous les comptes.
 * Thème par défaut : orange ; « Orange vif » (#E73E01) et le bleu et vert de l'enseignante restent disponibles.
 */
export const AppearancePanel: React.FC<{ style?: object }> = ({ style }) => {
  const { user } = useSession();
  const saved = currentTheme();
  const [choice, setChoice] = useState<ThemeChoice>(saved);
  const [hex, setHex] = useState(saved.custom ?? "#B85A1C");
  const [info, setInfo] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const preview = paletteFor(choice);
  const lowContrast = contrast(preview.primary, "#FFFFFF") < 4.5;
  const changed = choice.id !== saved.id || (choice.id === "personnalise" && choice.custom !== saved.custom);

  const pick = (id: ThemeId) => { setInfo(null); setChoice(id === "personnalise" ? { id, custom: isHex(hex) ? hex.toUpperCase() : "#B85A1C" } : { id }); };
  const setCustom = (v: string) => {
    setHex(v);
    if (isHex(v)) setChoice({ id: "personnalise", custom: v.toUpperCase() });
  };
  const apply = async () => {
    setBusy(true);
    try {
      const reloaded = await saveTheme(choice, user?.id ?? "");
      if (!reloaded) setInfo("Thème de la mutuelle enregistré : il s'appliquera au prochain démarrage de l'application, pour tous les membres.");
    } catch (e) {
      setInfo(e instanceof Error ? e.message : "Changement de thème impossible.");
    } finally {
      setBusy(false);
    }
  };

  const options: { id: ThemeId; label: string; description: string; palette: Palette }[] = [
    ...(Object.keys(PALETTES) as (keyof typeof PALETTES)[]).map((id) => ({ id, ...PALETTES[id] })),
    { id: "personnalise", label: "Personnalisé", description: "Votre couleur principale", palette: paletteFor({ id: "personnalise", custom: isHex(hex) ? hex : undefined }) },
  ];

  return (
    <Panel style={style}>
      <PanelHeading title="Apparence de la mutuelle" subtitle="Couleurs de l'application pour tous les membres et postes." />
      <View style={styles.pad}>
        <View style={styles.grid}>
          {options.map((o) => {
            const on = choice.id === o.id;
            return (
              <Pressable key={o.id} onPress={() => pick(o.id)} accessibilityRole="radio" accessibilityState={{ selected: on }}
                style={[styles.option, on && { borderColor: o.palette.primary, borderWidth: 2 }]}>
                <View style={styles.dots}>
                  {[o.palette.primary, o.palette.banner, o.palette.mint].map((c) => <View key={c} style={[styles.dot, { backgroundColor: c }]} />)}
                </View>
                <Text style={styles.label}>{o.label}</Text>
                <Text style={styles.desc}>{o.description}</Text>
                {on ? <View style={[styles.check, { backgroundColor: o.palette.primary }]}><Icon name="check" size={12} color="#FFFFFF" /></View> : null}
              </Pressable>
            );
          })}
        </View>

        {choice.id === "personnalise" ? (
          <View style={{ marginTop: 14, gap: 10 }}>
            <View style={styles.swatches}>
              {SWATCHES.map((c) => (
                <Pressable key={c} onPress={() => setCustom(c)} accessibilityLabel={`Couleur ${c}`}
                  style={[styles.swatch, { backgroundColor: c }, choice.custom === c && styles.swatchOn]} />
              ))}
            </View>
            <TextInput value={hex} onChangeText={setCustom} autoCapitalize="characters" maxLength={7} placeholder="#RRGGBB"
              style={styles.hex} placeholderTextColor={COLORS.mutedForeground} />
          </View>
        ) : null}

        <View style={[styles.preview, { backgroundColor: preview.background, borderColor: preview.border }]}>
          <View style={[styles.previewBanner, { backgroundColor: preview.banner }]}>
            <Text style={[styles.previewTitle, { color: preview.bannerInk }]}>Aperçu</Text>
          </View>
          <View style={{ flexDirection: "row", gap: 8, alignItems: "center", flexWrap: "wrap" }}>
            <View style={[styles.previewBtn, { backgroundColor: preview.primary }]}><Text style={styles.previewBtnText}>Bouton principal</Text></View>
            <View style={[styles.previewChip, { backgroundColor: preview.accent }]}><Text style={{ ...TYPOGRAPHY.small, color: preview.primary, fontFamily: FONTS.semibold }}>Menu actif</Text></View>
          </View>
        </View>
        {lowContrast ? <Text style={styles.warn}>Cette couleur est claire : le texte blanc des boutons sera moins lisible.</Text> : null}
        {info ? <Text style={styles.info}>{info}</Text> : null}
        <Button title="Appliquer" icon="check" onPress={apply} loading={busy} disabled={!changed || (choice.id === "personnalise" && !isHex(hex))}
          style={{ marginTop: 14, alignSelf: "flex-start" }} />
      </View>
    </Panel>
  );
};

const styles = StyleSheet.create({
  pad: { paddingHorizontal: 21, paddingBottom: 18 },
  grid: { flexDirection: "row", flexWrap: "wrap", gap: 10 },
  option: { width: 150, borderWidth: 1, borderColor: COLORS.border, borderRadius: RADIUS.lg, padding: 12, backgroundColor: COLORS.card, gap: 4 },
  dots: { flexDirection: "row", gap: 4, marginBottom: 6 },
  dot: { width: 18, height: 18, borderRadius: 9, borderWidth: 1, borderColor: "rgba(0,0,0,0.06)" },
  label: { ...TYPOGRAPHY.smallMedium, color: COLORS.foreground },
  desc: { ...TYPOGRAPHY.tiny, color: COLORS.mutedForeground },
  check: { position: "absolute", top: 8, right: 8, width: 20, height: 20, borderRadius: 10, alignItems: "center", justifyContent: "center" },
  swatches: { flexDirection: "row", gap: 8, flexWrap: "wrap" },
  swatch: { width: 30, height: 30, borderRadius: 15 },
  swatchOn: { borderWidth: 3, borderColor: COLORS.foreground },
  hex: { width: 130, minHeight: 40, borderWidth: 1, borderColor: COLORS.border, borderRadius: RADIUS.md, paddingHorizontal: 10, fontFamily: FONTS.medium, color: COLORS.foreground },
  preview: { marginTop: 16, borderWidth: 1, borderRadius: RADIUS.lg, padding: 12, gap: 10 },
  previewBanner: { borderRadius: RADIUS.md, padding: 10 },
  previewTitle: { fontFamily: FONTS.bold, fontSize: 15 },
  previewBtn: { borderRadius: RADIUS.md, paddingHorizontal: 14, paddingVertical: 9 },
  previewBtnText: { fontFamily: FONTS.semibold, fontSize: 13, color: "#FFFFFF" },
  previewChip: { borderRadius: RADIUS.md, paddingHorizontal: 12, paddingVertical: 8 },
  warn: { ...TYPOGRAPHY.small, color: COLORS.warning, marginTop: 10 },
  info: { ...TYPOGRAPHY.small, color: COLORS.primary, marginTop: 10 },
});
