import React from "react";
import { Pressable, StyleSheet, Text, View } from "react-native";
import { Icon } from "../ui/Icon";
import { COLORS, FONTS } from "../../theme/tokens";
import { useOffline } from "../../offline/network";
import { synchroniser } from "../../offline/outbox";
import { dateTime } from "../../utils/format";

/**
 * Bandeau « hors ligne d'abord » : signale que les données viennent de l'appareil,
 * et le nombre d'opérations qui attendent le retour du réseau.
 */
export const OfflineBanner: React.FC = () => {
  const s = useOffline();
  if (s.online && s.enAttente === 0 && !s.synchronisation) return null;
  const hors = !s.online;
  const texte = hors
    ? `Hors ligne${s.donneesDu ? ` : données du ${dateTime(s.donneesDu)}` : ""}. Les validations reprendront au retour du réseau.`
    : s.synchronisation ? "Synchronisation en cours…" : "";
  return (
    <View style={[styles.bar, hors ? styles.off : styles.sync]} accessibilityRole="alert">
      <Icon name={hors ? "wifi-off" : "refresh-cw"} size={15} color={hors ? COLORS.warning : COLORS.primary} />
      <Text style={styles.text} numberOfLines={2}>
        {texte}
        {s.enAttente > 0 ? `${texte ? " " : ""}${s.enAttente} opération(s) en attente de synchronisation.` : ""}
      </Text>
      {s.enAttente > 0 && !s.synchronisation ? (
        <Pressable onPress={() => { synchroniser(); }} accessibilityRole="button" style={styles.btn}>
          <Text style={styles.btnText}>Synchroniser</Text>
        </Pressable>
      ) : null}
    </View>
  );
};

const styles = StyleSheet.create({
  bar: { flexDirection: "row", alignItems: "center", gap: 9, paddingHorizontal: 16, paddingVertical: 9, borderBottomWidth: 1 },
  off: { backgroundColor: COLORS.warningBg, borderColor: COLORS.border },
  sync: { backgroundColor: COLORS.secondary, borderColor: COLORS.border },
  text: { flex: 1, fontFamily: FONTS.medium, fontSize: 12, color: COLORS.foreground },
  btn: { paddingHorizontal: 10, paddingVertical: 5, borderRadius: 6, borderWidth: 1, borderColor: COLORS.border, backgroundColor: COLORS.card },
  btnText: { fontFamily: FONTS.semibold, fontSize: 12, color: COLORS.primary },
});
