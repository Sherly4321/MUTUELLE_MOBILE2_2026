import React, { useState } from "react";
import { Linking, StyleSheet, Text, View } from "react-native";
import { Button } from "./Button";
import { absoluteUrl } from "../../api/client";
import { isOnline } from "../../offline/network";
import { COLORS, TYPOGRAPHY } from "../../theme/tokens";

export type TypeDocument = "bilan-membres" | "bilan-caisses" | "historique" | "releve" | "membres" | "suivi-annuel";

/**
 * Bouton « Télécharger » : le serveur produit le document en PDF,
 * le navigateur (ou le téléphone) le télécharge. Il faut le réseau.
 */
export const ExportButtons: React.FC<{ type: TypeDocument; params?: Record<string, string | undefined>; label?: string }> = ({ type, params = {}, label = "Télécharger" }) => {
  const [msg, setMsg] = useState<string | null>(null);
  const telecharger = async () => {
    setMsg(null);
    if (!isOnline()) { setMsg("Hors ligne : les documents sont produits par le serveur, réessayez au retour du réseau."); return; }
    try {
      await Linking.openURL(absoluteUrl("document", { type }, { ...params, format: "pdf" }));
    } catch {
      setMsg("Impossible d'ouvrir le document sur cet appareil.");
    }
  };
  return (
    <View>
      <Button title={label} icon="download" size="sm" variant="secondary" onPress={telecharger} />
      {msg ? <Text style={styles.msg}>{msg}</Text> : null}
    </View>
  );
};

const styles = StyleSheet.create({
  msg: { ...TYPOGRAPHY.small, color: COLORS.warning, marginTop: 6, maxWidth: 320 },
});
