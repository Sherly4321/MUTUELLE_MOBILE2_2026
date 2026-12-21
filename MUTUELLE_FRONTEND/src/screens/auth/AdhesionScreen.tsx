import React, { useState } from "react";
import { KeyboardAvoidingView, Platform, ScrollView, StyleSheet, Text, View } from "react-native";
import { useNavigation } from "@react-navigation/native";
import type { NativeStackNavigationProp } from "@react-navigation/native-stack";
import { useSafeAreaInsets } from "react-native-safe-area-context";
import { Button, Icon, InfoBox, ServerErrorView, TextField } from "../../components/ui";
import { Logo } from "../../components/layout/Logo";
import { COLORS, FONTS, RADIUS, SHADOW, TYPOGRAPHY } from "../../theme/tokens";
import { invalidInputError } from "../../errors/classifyServerError";
import { adhesionsApi } from "../../services/api";
import type { AuthStackParamList } from "../../navigation/types";

const EMAIL = /^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$/;
const PHONE = /^(?:\+?237)?[26]\d{8}$/;

/**
 * Demande d'adhésion en ligne (réunion §3.11) — page publique, ouverte par le lien /adhesion.
 * La demande est transmise au secrétaire général, seul habilité à la valider : le candidat
 * ne devient membre qu'après cette validation.
 */
export default function AdhesionScreen() {
  const navigation = useNavigation<NativeStackNavigationProp<AuthStackParamList>>();
  const insets = useSafeAreaInsets();
  const [nom, setNom] = useState("");
  const [prenom, setPrenom] = useState("");
  const [couriel, setCouriel] = useState("");
  const [telephone, setTelephone] = useState("");
  const [parrain, setParrain] = useState("");
  const [message, setMessage] = useState("");
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const [sent, setSent] = useState(false);
  const [queued, setQueued] = useState(false);

  const submit = async () => {
    setError(null);
    const tel = telephone.replace(/\s/g, "");
    if (!nom.trim()) return setError(invalidInputError("Le nom est obligatoire."));
    if (!EMAIL.test(couriel.trim())) return setError(invalidInputError("Saisissez une adresse courriel valide."));
    if (!PHONE.test(tel)) return setError(invalidInputError("Saisissez un numéro camerounais valide (6XXXXXXXX ou 2XXXXXXXX)."));
    setLoading(true);
    try {
      const r = await adhesionsApi.soumettre({
        nom: nom.trim(), prenom: prenom.trim() || undefined, couriel: couriel.trim().toLowerCase(), telephone: tel,
        parrain: parrain.trim() || undefined, message: message.trim() || undefined,
      });
      setQueued(!!(r as unknown as { queued?: boolean }).queued);
      setSent(true);
    } catch (e) {
      setError(e);
    } finally {
      setLoading(false);
    }
  };

  const goLogin = () => (navigation.canGoBack() ? navigation.goBack() : navigation.navigate("Login"));

  return (
    <KeyboardAvoidingView style={styles.root} behavior={Platform.OS === "ios" ? "padding" : undefined}>
      <ScrollView contentContainerStyle={[styles.wrap, { paddingTop: insets.top + 24, paddingBottom: insets.bottom + 24 }]} keyboardShouldPersistTaps="handled">
        <View style={styles.card}>
          <View style={styles.brandRow}>
            <Logo size={38} />
            <Text style={styles.brandName}>Mutuelle</Text>
          </View>
          {sent ? (
            <View style={{ gap: 14, marginTop: 18 }}>
              <View style={styles.okIcon}><Icon name="check" size={26} color={COLORS.primary} /></View>
              <Text style={styles.h1}>{queued ? "Demande enregistrée" : "Demande envoyée"}</Text>
              <Text style={styles.sub}>
                {queued
                  ? "Vous êtes hors ligne : votre demande est gardée sur cet appareil et sera envoyée automatiquement au retour du réseau."
                  : "Votre demande a été transmise au secrétaire général. Après validation, vous recevrez vos identifiants de connexion."}
              </Text>
              <Button title="Retour à la connexion" icon="arrow-left" variant="secondary" onPress={goLogin} />
            </View>
          ) : (
            <>
              <Text style={[styles.h1, { marginTop: 18 }]}>Demande d'adhésion</Text>
              <Text style={styles.sub}>Remplissez ce formulaire : le secrétaire général examinera votre demande.</Text>
              <View style={{ gap: 4, marginTop: 14 }}>
                <TextField label="Nom" required value={nom} onChangeText={setNom} autoComplete="family-name" />
                <TextField label="Prénom" value={prenom} onChangeText={setPrenom} autoComplete="given-name" />
                <TextField label="Adresse e-mail" required value={couriel} onChangeText={setCouriel} autoCapitalize="none"
                  keyboardType="email-address" autoComplete="email" placeholder="nom@exemple.com" />
                <TextField label="Téléphone" required value={telephone} onChangeText={setTelephone} keyboardType="phone-pad"
                  autoComplete="tel" placeholder="6XXXXXXXX" />
                <TextField label="Parrain (facultatif)" value={parrain} onChangeText={setParrain} autoCapitalize="none"
                  helper="E-mail ou téléphone du membre qui vous parraine." />
                <TextField label="Message (facultatif)" value={message} onChangeText={setMessage} multiline maxLength={500} />
              </View>
              <InfoBox>
                <Text style={[TYPOGRAPHY.small, { color: COLORS.primary }]}>
                  Vous ne devenez membre qu'après validation par le secrétaire général et paiement de l'inscription.
                </Text>
              </InfoBox>
              {error ? <ServerErrorView error={error} mode="inline" title="Envoi impossible" onRetry={submit} /> : null}
              <Button title="Envoyer ma demande" iconRight="send" onPress={submit} loading={loading} fullWidth style={{ marginTop: 18 }} />
              <Button title="J'ai déjà un compte" variant="ghost" onPress={goLogin} fullWidth style={{ marginTop: 8 }} />
            </>
          )}
        </View>
      </ScrollView>
    </KeyboardAvoidingView>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1, backgroundColor: COLORS.background },
  wrap: { flexGrow: 1, alignItems: "center", justifyContent: "center", paddingHorizontal: 16 },
  card: { width: "100%", maxWidth: 480, backgroundColor: COLORS.card, borderWidth: 1, borderColor: COLORS.border, borderRadius: RADIUS.xxl, padding: 24, ...SHADOW },
  brandRow: { flexDirection: "row", alignItems: "center", gap: 10 },
  brandName: { fontFamily: FONTS.bold, fontSize: 20, letterSpacing: -0.6, color: COLORS.foreground },
  h1: { ...TYPOGRAPHY.h1, color: COLORS.foreground },
  sub: { ...TYPOGRAPHY.small, color: COLORS.mutedForeground, marginTop: 6 },
  okIcon: { width: 54, height: 54, borderRadius: 27, backgroundColor: COLORS.secondary, alignItems: "center", justifyContent: "center" },
});
