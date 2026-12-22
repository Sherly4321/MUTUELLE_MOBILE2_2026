import React, { useState } from "react";
import { Modal as RNModal, Pressable, ScrollView, StyleSheet, Text, View } from "react-native";
import { useNavigation } from "@react-navigation/native";
import { NativeStackNavigationProp } from "@react-navigation/native-stack";
import { useSafeAreaInsets } from "react-native-safe-area-context";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { COLORS, FONTS, RADIUS, SHADOW, TYPOGRAPHY } from "../../theme/tokens";
import { useResponsive } from "../../theme/useResponsive";
import { Icon } from "../ui/Icon";
import { Avatar } from "../ui/Avatar";
import { Logo } from "./Logo";
import { OfflineBanner } from "./OfflineBanner";
import { useOffline } from "../../offline/network";
import { oublierEchec } from "../../offline/outbox";
import { ROLE_LABELS, useSession } from "../../session/SessionContext";
import { ESPACE_LABELS, MENU } from "../../navigation/menu";
import { FEATURES, FeatureKey } from "../../navigation/featureRegistry";
import type { AppStackParamList, NavKey } from "../../navigation/types";
import { exercicesApi, notificationsApi, remboursementsApi, sortiesApi, versementsApi } from "../../services/api";
import { date, dateTime } from "../../utils/format";
import type { NotificationItem } from "../../types";

type Nav = NativeStackNavigationProp<AppStackParamList>;

/**
 * Coque de l'application (Workspace du design) :
 *  - ≥ 700 px : barre latérale fixe (navigation de l'espace + fonctions), barre du haut, pied de page ;
 *  - < 700 px : barre du haut avec bouton ☰ (tiroir latéral) + barre de 4 onglets en bas.
 * Pas de sélecteur de rôle : l'espace découle du compte connecté.
 */
export const Workspace: React.FC<{ active: NavKey; activeFeature?: FeatureKey; children: React.ReactNode }> = ({ active, activeFeature, children }) => {
  const navigation = useNavigation<Nav>();
  const { user, espace } = useSession();
  const { isPhone, sidebarWidth } = useResponsive();
  const insets = useSafeAreaInsets();
  const [drawer, setDrawer] = useState(false);
  const [notifOpen, setNotifOpen] = useState(false);
  if (!user || !espace) return <>{children}</>;

  const go = (key: NavKey) => { setDrawer(false); navigation.navigate(key); };
  const goFeature = (key: FeatureKey) => { setDrawer(false); navigation.navigate("Feature", { key }); };
  const entries = MENU[espace];
  const showFeatures = espace !== "membre";

  const sidebar = (
    <View style={[styles.sidebar, { width: isPhone ? 280 : sidebarWidth, paddingTop: insets.top + 28 }]}>
      <Pressable style={styles.brand} onPress={() => go("Accueil")} accessibilityRole="link" accessibilityLabel="Accueil">
        <Logo size={40} />
        <View>
          <Text style={styles.brandName}>Mutuelle</Text>
          <Text style={styles.brandSub}>ENSPY · ENSEMBLE, PLUS LOIN</Text>
        </View>
      </Pressable>
      <Text style={styles.wsLabel}>{ESPACE_LABELS[espace]}</Text>
      <ScrollView style={{ flex: 1 }} showsVerticalScrollIndicator={false}>
        {entries.map((e) => (
          <NavItem key={e.key} icon={e.icon} label={e.label} active={e.key === active && !activeFeature} onPress={() => go(e.key)} />
        ))}
        {showFeatures ? (
          <>
            <Text style={[styles.wsLabel, { marginTop: 22 }]}>{espace === "admin" ? "GESTION" : "CONSULTATION"}</Text>
            {FEATURES.map((f) => (
              <NavItem key={f.key} icon={f.icon} label={f.label} small active={activeFeature === f.key} onPress={() => goFeature(f.key)} />
            ))}
          </>
        ) : null}
      </ScrollView>
      <ExerciseMini />
      <View style={styles.sideFooter}>
        <Icon name="shield" size={13} color={COLORS.mutedForeground} />
        <Text style={styles.sideFooterText}>Votre mutuelle, en toute confiance.</Text>
      </View>
    </View>
  );

  return (
    <View style={styles.root}>
      {!isPhone ? sidebar : null}
      <View style={styles.main}>
        <View style={[styles.topbar, { paddingTop: insets.top + (isPhone ? 8 : 0), minHeight: (isPhone ? 60 : 76) + insets.top }]}>
          <View style={styles.topLeft}>
            {isPhone ? (
              <Pressable style={styles.iconBtn} onPress={() => setDrawer(true)} accessibilityRole="button" accessibilityLabel="Ouvrir la navigation">
                <Icon name="menu" size={22} color={COLORS.foreground} />
              </Pressable>
            ) : null}
            <Text style={styles.institution} numberOfLines={1}>Mutuelle des enseignants</Text>
            {!isPhone ? <><View style={styles.divider} /><Text style={styles.school} numberOfLines={1}>École Polytechnique de Yaoundé</Text></> : null}
          </View>
          <View style={styles.topRight}>
            <Notifications open={notifOpen} setOpen={setNotifOpen} onOpenFeature={(k) => { setNotifOpen(false); goFeature(k); }} onOpenDemandes={() => go("Demandes")} />
            <Pressable style={[styles.profile, isPhone && styles.profilePhone]} onPress={() => go("Profil")} accessibilityRole="button" accessibilityLabel="Mon profil">
              <Avatar first={user.firstName} last={user.displayName.split(" ").slice(-1)[0]} size={34} />
              {!isPhone ? (
                <View>
                  <Text style={styles.profileName} numberOfLines={1}>{user.displayName}</Text>
                  <Text style={styles.profileRole}>{ROLE_LABELS[user.role]}</Text>
                </View>
              ) : null}
            </Pressable>
          </View>
        </View>
        <OfflineBanner />
        <View style={styles.content}>{children}</View>
        {isPhone ? (
          <View style={[styles.tabs, { paddingBottom: Math.max(insets.bottom, 6) }]}>
            {entries.map((e) => {
              const on = e.key === active && !activeFeature || (e.key === "Hub" && !!activeFeature);
              return (
                <Pressable key={e.key} style={styles.tab} onPress={() => go(e.key)} accessibilityRole="tab" accessibilityState={{ selected: on }} accessibilityLabel={e.label}>
                  <View style={[styles.tabPill, on && styles.tabPillOn]}><Icon name={e.icon} size={19} color={on ? COLORS.primary : COLORS.mutedForeground} /></View>
                  <Text style={[styles.tabText, on && styles.tabTextOn]} numberOfLines={1}>{e.label}</Text>
                </Pressable>
              );
            })}
          </View>
        ) : null}
      </View>
      {isPhone ? (
        <RNModal visible={drawer} transparent animationType="fade" onRequestClose={() => setDrawer(false)}>
          <View style={styles.drawerRoot}>
            {sidebar}
            <Pressable style={styles.drawerOverlay} onPress={() => setDrawer(false)} accessibilityLabel="Fermer la navigation" />
          </View>
        </RNModal>
      ) : null}
    </View>
  );
};

const NavItem: React.FC<{ icon: React.ComponentProps<typeof Icon>["name"]; label: string; active: boolean; onPress: () => void; small?: boolean }> = ({ icon, label, active, onPress, small }) => (
  <Pressable onPress={onPress} accessibilityRole="link" accessibilityState={{ selected: active }}
    style={({ pressed }) => [styles.navItem, small && styles.navSmall, active && styles.navActive, pressed && !active && styles.navPressed]}>
    <Icon name={icon} size={small ? 16 : 18} color={active ? COLORS.primary : COLORS.mutedForeground} />
    <Text style={[styles.navText, small && { fontSize: 12 }, active && styles.navTextActive]} numberOfLines={1}>{label}</Text>
  </Pressable>
);

/** .exercise-mini : exercice en cours, lu sur le serveur. */
const ExerciseMini: React.FC = () => {
  const q = useQuery({ queryKey: ["exercice-en-cours"], queryFn: exercicesApi.enCours, retry: 0 });
  const label = q.data ? `Exercice ouvert le ${date(q.data.dateOuverture)}` : q.isLoading ? "Exercice…" : "Aucun exercice en cours";
  return (
    <View style={styles.exMini}>
      <View style={[styles.liveDot, !q.data && { backgroundColor: COLORS.mutedForeground }]} />
      <Text style={styles.exText} numberOfLines={1}>{label}</Text>
      {q.data ? <Text style={styles.exStatus}>{q.data.statut}</Text> : null}
    </View>
  );
};

/**
 * Cloche (réunion §3.12) : notifications enregistrées sur le serveur (adhésions, messages du bureau…)
 * et, pour les responsables, opérations en attente de décision. Relue toutes les 30 secondes.
 */
const Notifications: React.FC<{ open: boolean; setOpen: (v: boolean) => void; onOpenFeature: (k: FeatureKey) => void; onOpenDemandes: () => void }> = ({ open, setOpen, onOpenFeature, onOpenDemandes }) => {
  const { espace, user } = useSession();
  const qc = useQueryClient();
  const admin = espace !== "membre";
  const dest = { membreId: user?.membreId, role: user && user.role !== "MB" ? user.role : undefined };
  const notifs = useQuery({
    queryKey: ["notifications", dest.membreId, dest.role],
    queryFn: () => notificationsApi.lister(dest),
    enabled: !!(dest.membreId || dest.role), retry: 0, refetchInterval: 30000,
  });
  const v = useQuery({ queryKey: ["versements", "en-attente"], queryFn: versementsApi.enAttente, enabled: admin, retry: 0 });
  const s = useQuery({ queryKey: ["sorties", "en-attente-sg"], queryFn: sortiesApi.enAttentePremierNiveau, enabled: admin, retry: 0 });
  const s2 = useQuery({ queryKey: ["sorties", "en-attente-tr"], queryFn: sortiesApi.enAttenteSecondNiveau, enabled: admin, retry: 0 });
  const r = useQuery({ queryKey: ["remboursements", "en-attente"], queryFn: remboursementsApi.enAttente, enabled: admin, retry: 0 });
  const items = admin ? [
    { n: v.data?.length ?? 0, t: "versement(s) en attente de validation" },
    { n: (s.data?.length ?? 0) + (s2.data?.length ?? 0), t: "demande(s) de sortie à décider" },
    { n: r.data?.length ?? 0, t: "remboursement(s) à valider" },
  ].filter((i) => i.n > 0) : [];
  const list = (notifs.data ?? []).slice(0, 20);
  const { echecs } = useOffline();
  const unread = (notifs.data ?? []).filter((n) => !n.lu).length;
  // Une nouvelle notification (décision, décaissement…) : on relit les écrans pour actualiser dette, épargne, statuts.
  const dernier = React.useRef<number | null>(null);
  React.useEffect(() => {
    if (dernier.current !== null && unread > dernier.current) {
      qc.invalidateQueries({ predicate: (q) => q.queryKey[0] !== "notifications" });
    }
    dernier.current = unread;
  }, [unread, qc]);
  const hasDot = unread > 0 || items.length > 0 || echecs.length > 0;
  const refresh = () => qc.invalidateQueries({ queryKey: ["notifications"] });
  const openItem = async (n: NotificationItem) => {
    if (!n.lu) await notificationsApi.marquerLue(n.id).catch(() => {});
    refresh();
    if (n.lien && admin && FEATURES.some((f) => f.key === n.lien)) onOpenFeature(n.lien as FeatureKey);
    else if (n.lien === "mes-demandes" && !admin) { setOpen(false); onOpenDemandes(); }
  };
  return (
    <View>
      <Pressable style={styles.iconBtn} onPress={() => setOpen(!open)} accessibilityRole="button"
        accessibilityLabel={unread > 0 ? `Notifications, ${unread} non lue(s)` : "Notifications"}>
        <Icon name="bell" size={20} color={COLORS.mutedForeground} />
        {unread > 0 ? <View style={styles.bellCount}><Text style={styles.bellCountText}>{unread > 9 ? "9+" : unread}</Text></View>
          : hasDot ? <View style={styles.bellDot} /> : null}
      </Pressable>
      <RNModal visible={open} transparent animationType="fade" onRequestClose={() => setOpen(false)}>
        <Pressable style={styles.notifBackdrop} onPress={() => setOpen(false)}>
          <Pressable style={styles.notifPanel} onPress={() => {}}>
            <View style={styles.notifHead}>
              <Text style={TYPOGRAPHY.h2}>Notifications</Text>
              {unread > 0 ? (
                <Pressable onPress={() => { notificationsApi.toutLu(dest).catch(() => {}).finally(refresh); }} accessibilityRole="button">
                  <Text style={styles.notifAction}>Tout marquer comme lu</Text>
                </Pressable>
              ) : null}
            </View>
            <ScrollView style={{ maxHeight: 420 }}>
              {echecs.map((e) => (
                <View key={e.id} style={styles.notifRow}>
                  <Icon name="alert-triangle" size={15} color={COLORS.destructive} />
                  <View style={{ flex: 1 }}>
                    <Text style={[styles.notifTitle, { fontFamily: FONTS.semibold }]}>{e.libelle} non envoyé(e)</Text>
                    <Text style={styles.notifText}>Refusé à la synchronisation : {e.message}</Text>
                    <Text style={styles.notifDate}>{dateTime(e.date)}</Text>
                  </View>
                  <Pressable onPress={() => oublierEchec(e.id)} accessibilityRole="button" accessibilityLabel="Ignorer">
                    <Icon name="x" size={15} color={COLORS.mutedForeground} />
                  </Pressable>
                </View>
              ))}
              {items.map((i) => <Text key={i.t} style={styles.notifItem}><Text style={{ fontFamily: FONTS.semibold }}>{i.n}</Text> {i.t}</Text>)}
              {list.map((n) => (
                <Pressable key={n.id} onPress={() => openItem(n)} style={styles.notifRow} accessibilityRole="button">
                  {!n.lu ? <View style={styles.unreadDot} /> : <View style={{ width: 7 }} />}
                  <View style={{ flex: 1 }}>
                    <Text style={[styles.notifTitle, !n.lu && { fontFamily: FONTS.semibold }]}>{n.titre}</Text>
                    <Text style={styles.notifText}>{n.message}</Text>
                    <Text style={styles.notifDate}>{dateTime(n.dateCreation)}</Text>
                  </View>
                </Pressable>
              ))}
              {items.length === 0 && list.length === 0 && echecs.length === 0 ? <Text style={styles.notifItem}>Aucune notification.</Text> : null}
            </ScrollView>
          </Pressable>
        </Pressable>
      </RNModal>
    </View>
  );
};

const styles = StyleSheet.create({
  root: { flex: 1, flexDirection: "row", backgroundColor: COLORS.background },
  main: { flex: 1, minWidth: 0 },
  content: { flex: 1 },
  sidebar: { backgroundColor: COLORS.sidebar, borderRightWidth: 1, borderColor: COLORS.border, paddingHorizontal: 17, paddingBottom: 18, height: "100%" },
  brand: { flexDirection: "row", alignItems: "center", gap: 11, paddingHorizontal: 8 },
  brandName: { fontFamily: FONTS.bold, fontSize: 22, letterSpacing: -0.9, color: COLORS.foreground },
  brandSub: { fontFamily: FONTS.semibold, fontSize: 7.5, letterSpacing: 1.1, color: COLORS.mutedForeground, marginTop: 4 },
  wsLabel: { fontFamily: FONTS.semibold, fontSize: 9.5, letterSpacing: 1.5, color: COLORS.mutedForeground, marginTop: 36, marginBottom: 12, marginHorizontal: 12 },
  navItem: { flexDirection: "row", alignItems: "center", gap: 11, paddingHorizontal: 12, paddingVertical: 11, borderRadius: RADIUS.md, marginBottom: 4, minHeight: 42 },
  navSmall: { paddingVertical: 8, minHeight: 36, marginBottom: 2 },
  navActive: { backgroundColor: COLORS.accent },
  navPressed: { backgroundColor: COLORS.muted },
  navText: { fontFamily: FONTS.regular, fontSize: 13, color: COLORS.mutedForeground, flex: 1 },
  navTextActive: { fontFamily: FONTS.semibold, color: COLORS.primary },
  exMini: { borderWidth: 1, borderColor: COLORS.border, borderRadius: RADIUS.md, marginTop: 16, padding: 11, flexDirection: "row", alignItems: "center", gap: 7 },
  liveDot: { width: 6, height: 6, borderRadius: 3, backgroundColor: COLORS.primary },
  exText: { fontFamily: FONTS.regular, fontSize: 10.5, color: COLORS.foreground, flex: 1 },
  exStatus: { fontFamily: FONTS.medium, fontSize: 9.5, color: COLORS.primary },
  sideFooter: { borderTopWidth: 1, borderColor: COLORS.border, paddingTop: 16, marginTop: 13, flexDirection: "row", gap: 7, alignItems: "center", paddingHorizontal: 5 },
  sideFooterText: { fontFamily: FONTS.regular, fontSize: 10, color: COLORS.mutedForeground },
  topbar: { backgroundColor: COLORS.card, borderBottomWidth: 1, borderColor: COLORS.border, flexDirection: "row", alignItems: "center", justifyContent: "space-between", paddingHorizontal: 20, gap: 12 },
  topLeft: { flexDirection: "row", alignItems: "center", gap: 14, flexShrink: 1 },
  topRight: { flexDirection: "row", alignItems: "center", gap: 12 },
  institution: { fontFamily: FONTS.medium, fontSize: 13, color: COLORS.foreground, flexShrink: 1 },
  divider: { width: 1, height: 17, backgroundColor: COLORS.border },
  school: { fontFamily: FONTS.regular, fontSize: 11, color: COLORS.mutedForeground, flexShrink: 1 },
  iconBtn: { width: 40, height: 40, borderRadius: RADIUS.sm, alignItems: "center", justifyContent: "center" },
  bellDot: { position: "absolute", top: 9, right: 10, width: 6, height: 6, borderRadius: 3, backgroundColor: COLORS.peachInk, borderWidth: 1, borderColor: COLORS.card },
  profile: { flexDirection: "row", alignItems: "center", gap: 9, borderLeftWidth: 1, borderColor: COLORS.border, paddingLeft: 16, minHeight: 44 },
  profilePhone: { borderLeftWidth: 0, paddingLeft: 0 },
  profileName: { fontFamily: FONTS.semibold, fontSize: 12, color: COLORS.foreground, maxWidth: 180 },
  profileRole: { fontFamily: FONTS.regular, fontSize: 10, color: COLORS.mutedForeground, marginTop: 2 },
  tabs: { flexDirection: "row", backgroundColor: COLORS.card, borderTopWidth: 1, borderColor: COLORS.border, paddingTop: 6 },
  tab: { flex: 1, alignItems: "center", gap: 3, minHeight: 50, justifyContent: "center" },
  tabPill: { paddingHorizontal: 16, paddingVertical: 4, borderRadius: 14 },
  tabPillOn: { backgroundColor: COLORS.accent },
  tabText: { fontFamily: FONTS.medium, fontSize: 10.5, color: COLORS.mutedForeground },
  tabTextOn: { fontFamily: FONTS.semibold, color: COLORS.primary },
  drawerRoot: { flex: 1, flexDirection: "row" },
  drawerOverlay: { flex: 1, backgroundColor: COLORS.overlay },
  notifBackdrop: { flex: 1, alignItems: "flex-end", paddingTop: 70, paddingHorizontal: 16 },
  notifPanel: { width: 340, maxWidth: "100%", backgroundColor: COLORS.card, borderWidth: 1, borderColor: COLORS.border, borderRadius: 10, padding: 20, ...SHADOW, shadowOpacity: 0.12 },
  notifItem: { ...TYPOGRAPHY.small, color: COLORS.foreground, paddingVertical: 12, borderBottomWidth: 1, borderColor: COLORS.border },
  notifHead: { flexDirection: "row", alignItems: "center", justifyContent: "space-between", gap: 10, marginBottom: 6 },
  notifAction: { ...TYPOGRAPHY.small, color: COLORS.primary, fontFamily: FONTS.semibold },
  notifRow: { flexDirection: "row", gap: 10, paddingVertical: 11, borderBottomWidth: 1, borderColor: COLORS.border },
  unreadDot: { width: 7, height: 7, borderRadius: 4, backgroundColor: COLORS.primary, marginTop: 5 },
  notifTitle: { ...TYPOGRAPHY.small, color: COLORS.foreground },
  notifText: { ...TYPOGRAPHY.small, color: COLORS.mutedForeground, marginTop: 2 },
  notifDate: { fontFamily: FONTS.regular, fontSize: 10, color: COLORS.mutedForeground, marginTop: 4 },
  bellCount: { position: "absolute", top: 4, right: 3, minWidth: 17, height: 17, paddingHorizontal: 4, borderRadius: 9, backgroundColor: COLORS.destructive, alignItems: "center", justifyContent: "center", borderWidth: 1.5, borderColor: COLORS.card },
  bellCountText: { fontFamily: FONTS.bold, fontSize: 9.5, color: COLORS.primaryForeground },
});
