import React, { useEffect, useRef, useState } from "react";
import { KeyboardAvoidingView, Platform, Pressable, ScrollView, StyleSheet, Text, View } from "react-native";
import { useSafeAreaInsets } from "react-native-safe-area-context";
import { Button, Icon, ServerErrorView, TextField } from "../../components/ui";
import { Logo } from "../../components/layout/Logo";
import { COLORS, FONTS, RADIUS, SHADOW, TYPOGRAPHY, withAlpha } from "../../theme/tokens";
import { useResponsive } from "../../theme/useResponsive";
import { businessError, classifyServerError, invalidInputError } from "../../errors/classifyServerError";
import { isNetworkError, reveillerServeur } from "../../api/client";
import { AccountKind, useSession } from "../../session/SessionContext";
import { useNavigation } from "@react-navigation/native";
import type { NativeStackNavigationProp } from "@react-navigation/native-stack";
import type { AuthStackParamList } from "../../navigation/types";

/**
 * Connexion (POST /api/auth/login-administration ou /api/auth/login-membre).
 * Responsable : Secrétaire générale (écriture) ou Président (lecture seule). Membre : espace personnel.
 */
export default function LoginScreen() {
  const { connecter } = useSession();
  const navigation = useNavigation<NativeStackNavigationProp<AuthStackParamList>>();
  const { isPhone } = useResponsive();
  const insets = useSafeAreaInsets();
  const [kind, setKind] = useState<AccountKind>("administration");
  const [login, setLogin] = useState("");
  const [password, setPassword] = useState("");
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<unknown>(null);
  /** Message affiché pendant que le serveur se réveille (offre gratuite de Render). */
  const [reveil, setReveil] = useState<string | null>(null);
  const monte = useRef(true);

  // Dès l'ouverture de la page, on réveille le serveur pendant que l'utilisateur saisit ses identifiants.
  useEffect(() => {
    monte.current = true;
    reveillerServeur().catch(() => {});
    return () => { monte.current = false; };
  }, []);

  const submit = async () => {
    setError(null);
    if (!login.trim() || !password) {
      setError(invalidInputError("Saisissez votre identifiant et votre mot de passe."));
      return;
    }
    setLoading(true);
    const debut = Date.now();
    try {
      // Serveur endormi : on attend son réveil et on réessaie, jusqu'à 3 minutes, au lieu d'accuser la connexion.
      for (;;) {
        try {
          await connecter(login.trim().toLowerCase(), password, kind);
          break;
        } catch (e) {
          if (!isNetworkError(e) || Date.now() - debut > 180000 || !monte.current) throw e;
          setReveil("Le serveur de la mutuelle se réveille (cela peut prendre 2 à 3 minutes). Nouvelle tentative automatique…");
          const pret = await reveillerServeur(Math.max(10000, 180000 - (Date.now() - debut)));
          if (!pret || !monte.current) throw e;
        }
      }
    } catch (e) {
      const c = classifyServerError(e);
      setError(
        c.status === 401 ? { ...businessError(c.message), title: "Identifiants refusés" }
        // 403 : membre inactif (inscription caduque) ou compte désactivé — message du serveur.
        : c.status === 403 ? { ...businessError(c.message), title: "Accès suspendu" }
        : e,
      );
    } finally {
      if (monte.current) { setLoading(false); setReveil(null); }
    }
  };

  const brand = (
    <View style={[styles.brand, isPhone ? { paddingTop: insets.top + 28 } : styles.brandSide]}>
      <View style={styles.rings} pointerEvents="none" />
      <View style={styles.rings2} pointerEvents="none" />
      <View style={styles.brandRow}>
        <Logo size={46} />
        <View>
          <Text style={styles.brandName}>Mutuelle</Text>
          <Text style={styles.brandSub}>ENSPY · ENSEMBLE, PLUS LOIN</Text>
        </View>
      </View>
      <View style={{ marginTop: isPhone ? 22 : 0 }}>
        <Text style={[styles.brandTitle, isPhone && { fontSize: 22, lineHeight: 28 }]}>Une communauté unie.{"\n"}Un avenir assuré.</Text>
        {!isPhone ? (
          <Text style={styles.brandText}>Épargne, emprunts, solidarité et assistance : suivez votre mutuelle en toute transparence.</Text>
        ) : null}
      </View>
      {!isPhone ? (
        <View style={styles.trust}>
          <Icon name="shield" size={15} color={COLORS.bannerInk} />
          <Text style={styles.trustText}>Votre mutuelle, en toute confiance.</Text>
        </View>
      ) : null}
    </View>
  );

  const form = (
    <View style={[styles.card, isPhone && styles.cardPhone]}>
      <View style={styles.eyebrowRow}><View style={styles.dot} /><Text style={styles.eyebrow}>ACCÈS SÉCURISÉ</Text></View>
      <Text style={styles.h1}>Connexion</Text>
      <Text style={styles.sub}>Mutuelle des enseignants · École Polytechnique de Yaoundé</Text>

      <View style={styles.switch} accessibilityRole="tablist">
        {(["administration", "membre"] as AccountKind[]).map((k) => (
          <Pressable key={k} onPress={() => { setKind(k); setError(null); }} accessibilityRole="tab" accessibilityState={{ selected: kind === k }}
            style={[styles.switchItem, kind === k && styles.switchOn]}>
            <Icon name={k === "administration" ? "briefcase" : "user"} size={15} color={kind === k ? COLORS.primary : COLORS.mutedForeground} />
            <Text style={[styles.switchText, kind === k && styles.switchTextOn]}>{k === "administration" ? "Responsable" : "Membre"}</Text>
          </Pressable>
        ))}
      </View>

      <TextField label={kind === "administration" ? "Identifiant du poste" : "Adresse e-mail"} value={login} onChangeText={setLogin}
        autoCapitalize="none" keyboardType="email-address" autoComplete="username" placeholder={kind === "administration" ? "poste@mutuelle.cm" : "nom@exemple.com"} />
      <TextField label="Mot de passe" value={password} onChangeText={setPassword} secureTextEntry autoComplete="password" onSubmitEditing={submit} placeholder="••••••••" />

      {reveil ? (
        <View style={styles.reveil} accessibilityRole="alert">
          <Icon name="clock" size={15} color={COLORS.primary} />
          <Text style={styles.reveilText}>{reveil}</Text>
        </View>
      ) : null}
      {error ? <ServerErrorView error={error} mode="inline" title="Connexion impossible" onRetry={submit} /> : null}

      <Button title="Se connecter" iconRight="arrow-up-right" onPress={submit} loading={loading} fullWidth style={{ marginTop: 22 }} />
      <Button title="Pas encore membre ? Demander mon adhésion" variant="ghost" icon="user-plus" onPress={() => navigation.navigate("Adhesion")} fullWidth style={{ marginTop: 8 }} />
    </View>
  );

  return (
    <KeyboardAvoidingView style={styles.root} behavior={Platform.OS === "ios" ? "padding" : undefined}>
      {isPhone ? (
        <ScrollView contentContainerStyle={{ paddingBottom: insets.bottom + 24 }} keyboardShouldPersistTaps="handled">
          {brand}
          {form}
        </ScrollView>
      ) : (
        <View style={styles.split}>
          {brand}
          <ScrollView contentContainerStyle={styles.formWrap} keyboardShouldPersistTaps="handled">{form}</ScrollView>
        </View>
      )}
    </KeyboardAvoidingView>
  );
}

const styles = StyleSheet.create({
  reveil: { flexDirection: "row", gap: 8, alignItems: "flex-start", marginTop: 12, padding: 10, borderRadius: RADIUS.md, backgroundColor: withAlpha(COLORS.primary, "14") },
  reveilText: { flex: 1, ...TYPOGRAPHY.small, color: COLORS.foreground },
  root: { flex: 1, backgroundColor: COLORS.background },
  split: { flex: 1, flexDirection: "row" },
  brand: { backgroundColor: COLORS.banner, padding: 28, overflow: "hidden" },
  brandSide: { width: "42%", maxWidth: 560, justifyContent: "space-between", paddingVertical: 48, paddingHorizontal: 44 },
  rings: { position: "absolute", right: -90, top: -90, width: 320, height: 320, borderRadius: 160, borderWidth: 36, borderColor: withAlpha(COLORS.card, "40") },
  rings2: { position: "absolute", left: -80, bottom: -120, width: 280, height: 280, borderRadius: 140, borderWidth: 26, borderColor: withAlpha(COLORS.card, "2E") },
  brandRow: { flexDirection: "row", alignItems: "center", gap: 12 },
  brandName: { fontFamily: FONTS.bold, fontSize: 26, letterSpacing: -0.9, color: COLORS.bannerInk },
  brandSub: { fontFamily: FONTS.semibold, fontSize: 8, letterSpacing: 1.1, color: withAlpha(COLORS.bannerInk, "B3"), marginTop: 4 },
  brandTitle: { fontFamily: FONTS.bold, fontSize: 34, lineHeight: 42, letterSpacing: -1, color: COLORS.bannerInk },
  brandText: { ...TYPOGRAPHY.body, color: withAlpha(COLORS.bannerInk, "C7"), marginTop: 14, maxWidth: 380 },
  trust: { flexDirection: "row", gap: 8, alignItems: "center" },
  trustText: { ...TYPOGRAPHY.small, color: COLORS.bannerInk },
  formWrap: { flexGrow: 1, alignItems: "center", justifyContent: "center", padding: 32 },
  card: { width: "100%", maxWidth: 430, backgroundColor: COLORS.card, borderWidth: 1, borderColor: COLORS.border, borderRadius: RADIUS.xxl, padding: 28, ...SHADOW },
  cardPhone: { maxWidth: undefined, width: undefined, margin: 16, marginTop: -18, padding: 22 },
  eyebrowRow: { flexDirection: "row", alignItems: "center", gap: 7 },
  dot: { width: 6, height: 6, borderRadius: 3, backgroundColor: COLORS.primary },
  eyebrow: { ...TYPOGRAPHY.eyebrow, color: COLORS.primary },
  h1: { ...TYPOGRAPHY.h1, color: COLORS.foreground, marginTop: 10 },
  sub: { ...TYPOGRAPHY.small, color: COLORS.mutedForeground, marginTop: 6 },
  switch: { flexDirection: "row", padding: 3, borderWidth: 1, borderColor: COLORS.border, borderRadius: RADIUS.md, backgroundColor: COLORS.background, marginTop: 22 },
  switchItem: { flex: 1, flexDirection: "row", gap: 7, alignItems: "center", justifyContent: "center", minHeight: 40, borderRadius: RADIUS.sm },
  switchOn: { backgroundColor: COLORS.card, ...SHADOW },
  switchText: { fontFamily: FONTS.medium, fontSize: 13, color: COLORS.mutedForeground },
  switchTextOn: { fontFamily: FONTS.semibold, color: COLORS.primary },
});
