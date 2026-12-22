import React, { useState } from "react";
import { Linking, StyleSheet, Text, View } from "react-native";
import { Button } from "./Button";
import { absoluteUrl } from "../../api/client";
import { isOnline } from "../../offline/network";
import { COLORS, TYPOGRAPHY } from "../../theme/tokens";

export type TypeDocument = "bilan" | "historique" | "releve" | "membres" | "suivi-annuel";

/**
 * Boutons « PDF » et « Word » (lot 12) : le serveur produit le document,
 * le navigateur (ou le téléphone) le télécharge. Il faut le réseau.
 */
export const ExportButtons: React.FC<{ type: TypeDocument; params?: Record<string, string | undefined>; label?: string }> = ({ type, params = {}, label }) => {
  const [msg, setMsg] = useState<string | null>(null);
  const ouvrir = async (format: "pdf" | "docx") => {
    setMsg(null);
    if (!isOnline()) { setMsg("Hors ligne : les documents sont produits par le serveur, réessayez au retour du réseau."); return; }
    try {
      await Linking.openURL(absoluteUrl("document", { type }, { ...params, format }));
    } catch {
      setMsg("Impossible d'ouvrir le document sur cet appareil.");
    }
  };
  return (
    <View>
      <View style={styles.row}>
        {label ? <Text style={styles.label}>{label}</Text> : null}
        <Button title="PDF" icon="file-text" size="sm" variant="secondary" onPress={() => ouvrir("pdf")} />
        <Button title="Word" icon="file" size="sm" variant="secondary" onPress={() => ouvrir("docx")} />
      </View>
      {msg ? <Text style={styles.msg}>{msg}</Text> : null}
    </View>
  );
};

const styles = StyleSheet.create({
  row: { flexDirection: "row", alignItems: "center", gap: 8, flexWrap: "wrap" },
  label: { ...TYPOGRAPHY.small, color: COLORS.mutedForeground },
  msg: { ...TYPOGRAPHY.small, color: COLORS.warning, marginTop: 6 },
});
