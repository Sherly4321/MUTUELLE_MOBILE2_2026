import React from "react";
import { Pressable, StyleSheet, Text, View } from "react-native";
import { useNavigation } from "@react-navigation/native";
import { NativeStackNavigationProp } from "@react-navigation/native-stack";
import { useQuery } from "@tanstack/react-query";
import {
  AmountText, AsyncContent, Badge, Banner, BottomNote, Button, DataTable, Donut, DonutLegend, Icon, MemberCell,
  Panel, PanelHeading, ProgressBar, ScreenHeader, StatCard,
} from "../../components/ui";
import { Page } from "../../components/layout/Page";
import { COLORS, FONTS, RADIUS, TONES, TYPOGRAPHY } from "../../theme/tokens";
import { useResponsive } from "../../theme/useResponsive";
import { bilansApi, exercicesApi, operationsApi, sessionsApi } from "../../services/api";
import { useMembres } from "../common";
import { useSession } from "../../session/SessionContext";
import type { AppStackParamList } from "../../navigation/types";
import type { FeatureKey } from "../../navigation/featureRegistry";
import { amount, date, dateTime, etatLabel, humanize, longToday } from "../../utils/format";
import type { OperationResponse } from "../../types";

type Nav = NativeStackNavigationProp<AppStackParamList>;

/**
 * Vue d'ensemble — Secrétaire générale (Accueil) et Président (Tableau de bord, lecture seule).
 * Chiffres : GET /api/bilan/global (calculé par le serveur) ; membres : GET /api/membres ;
 * dernières opérations : GET /api/operations ; exercice : GET /api/exercices/en-cours.
 */
export default function DashboardScreen() {
  const navigation = useNavigation<Nav>();
  const { user, isReadOnly } = useSession();
  const { statColumns, twoColumns } = useResponsive();
  const bilan = useQuery({ queryKey: ["bilan", "global"], queryFn: bilansApi.global });
  const membres = useMembres();
  const ops = useQuery({ queryKey: ["operations", "journal"], queryFn: () => operationsApi.journal() });
  const exercice = useQuery({ queryKey: ["exercice-en-cours"], queryFn: exercicesApi.enCours, retry: 0 });
  const sessions = useQuery({ queryKey: ["sessions", "en-cours"], queryFn: () => sessionsApi.lister(), retry: 0, enabled: !!exercice.data });
  const prochaine = (sessions.data ?? []).find((x) => x.statut === "PREVUE" && new Date(x.dateSession).getTime() >= Date.now());
  const open = (key: FeatureKey) => navigation.navigate("Feature", { key });

  const b = bilan.data;
  // Répartition des membres par état : simple comptage des valeurs renvoyées par le serveur.
  const etats = new Map<string, number>();
  (membres.data ?? []).forEach((m) => { const k = etatLabel(m.etat); etats.set(k, (etats.get(k) ?? 0) + 1); });
  const palette = [COLORS.primary, COLORS.warning, COLORS.inactive, COLORS.blueInk, COLORS.lavenderInk];
  const slices = [...etats.entries()].sort((a, b2) => b2[1] - a[1]).map(([label, value], i) => ({ label, value, color: palette[i % palette.length] }));
  const recent = (ops.data ?? []).slice().sort((a, c) => (c.dateOperation ?? "").localeCompare(a.dateOperation ?? "")).slice(0, 5);

  return (
    <Page>
      <ScreenHeader
        breadcrumb={[isReadOnly ? "Tableau de bord" : "Espace administration", "Vue d'ensemble"]}
        eyebrow="VOTRE MUTUELLE EN UN COUP D'ŒIL"
        live
        title={`Bonjour, ${user?.firstName ?? ""} ✦`}
        subtitle={isReadOnly ? "Consultation de la mutuelle en lecture seule." : "Voici ce qui se passe dans votre mutuelle aujourd'hui."}
        actions={
          <>
            <View style={styles.date}><Icon name="calendar" size={15} color={COLORS.mutedForeground} /><Text style={styles.dateText}>{longToday()}</Text></View>
            {!isReadOnly ? <Button title="Enregistrer une opération" icon="plus" onPress={() => open("epargne")} /> : <Badge label="Lecture seule" tone="info" />}
          </>
        }
      />

      <Banner
        title="Une communauté unie. Un avenir assuré."
        text="Ensemble, faisons grandir l'épargne et la solidarité de notre communauté."
        linkLabel={exercice.data ? `Exercice ouvert le ${date(exercice.data.dateOuverture)}` : "Exercices"}
        onLink={() => open("exercices")}
      />

      <AsyncContent isLoading={bilan.isLoading} error={bilan.error} onRetry={() => bilan.refetch()} loadingLabel="Calcul du bilan…">
        <View style={[styles.grid, { marginTop: 22 }]}>
          {[
            <StatCard key="t" label="Trésor de la mutuelle (caisses)" value={amount(b?.caisses.total)} icon="briefcase" tone="mint" trend={`Épargne : ${amount(b?.caisses.epargne)} FCFA`} sub="Total des trois caisses" neutral />,
            <StatCard key="m" label="Membres inscrits" value={amount(b?.effectifs.total)} icon="users" tone="blue" currency={false} trend={`${amount(b?.effectifs.actifs)} actifs`} sub={`${amount(b?.effectifs.inactifs)} inactifs`} />,
            <StatCard key="p" label="Emprunts en cours" value={amount(b?.pretsEnCours.resteDu)} icon="credit-card" tone="peach" trend={`${amount(b?.pretsEnCours.nombre)} emprunts actifs`} sub="Reste dû total" neutral />,
            <StatCard key="s" label="Caisse de solidarité" value={amount(b?.caisses.solidarite)} icon="heart" tone="lavender" trend={`Inscription : ${amount(b?.caisses.inscription)} FCFA`} sub="Fonds disponibles" neutral />,
          ].map((card, i) => <View key={i} style={{ width: `${100 / statColumns}%`, padding: 7 }}>{card}</View>)}
        </View>
      </AsyncContent>

      <View style={[styles.row, !twoColumns && styles.col]}>
        <Panel style={twoColumns ? styles.flex2 : styles.full}>
          <PanelHeading title="Caisses et engagements" subtitle="Situation financière de la mutuelle." right={<Icon name="pie-chart" size={18} color={COLORS.mutedForeground} />} />
          <View style={styles.pad}>
            {b ? (
              <>
                {[
                  { label: "Caisse Épargne", v: b.caisses.epargne, tone: "mint" as const },
                  { label: "Caisse Solidarité", v: b.caisses.solidarite, tone: "lavender" as const },
                  { label: "Caisse Inscription", v: b.caisses.inscription, tone: "blue" as const },
                ].map((c) => (
                  <View key={c.label} style={styles.caisse}>
                    <View style={styles.caisseTop}>
                      <View style={[styles.swatch, { backgroundColor: TONES[c.tone].ink }]} />
                      <Text style={styles.caisseLabel}>{c.label}</Text>
                      <Text style={styles.caisseValue}>{amount(c.v)} <Text style={styles.cur}>FCFA</Text></Text>
                    </View>
                    <ProgressBar ratio={b.caisses.total > 0 ? c.v / b.caisses.total : 0} />
                  </View>
                ))}
                <View style={styles.debts}>
                  <Text style={styles.debtsTitle}>Dettes des membres</Text>
                  <View style={styles.debtsRow}>
                    {[["Inscription", b.dettes.detteInscription], ["Solidarité", b.dettes.detteSolidarite], ["Emprunts", b.dettes.detteEmprunt]].map(([l, v]) => (
                      <View key={String(l)} style={styles.debt}><Text style={styles.debtLabel}>{l}</Text><Text style={styles.debtValue}>{amount(v)}</Text></View>
                    ))}
                  </View>
                </View>
              </>
            ) : null}
          </View>
        </Panel>

        <Panel style={twoColumns ? styles.flex1 : styles.full}>
          <PanelHeading title="Situation des membres" subtitle="Répartition par état." right={<Icon name="users" size={18} color={COLORS.mutedForeground} />} />
          <AsyncContent isLoading={membres.isLoading} error={membres.error} onRetry={() => membres.refetch()} isEmpty={!membres.data?.length} emptyTitle="Aucun membre">
            <Donut slices={slices} total={membres.data?.length ?? 0} caption="membres au total" />
            <DonutLegend slices={slices} total={membres.data?.length ?? 0} />
          </AsyncContent>
          <Pressable style={styles.bottomLink} onPress={() => open("membres")} accessibilityRole="link">
            <Text style={styles.bottomLinkText}>Consulter les membres</Text><Icon name="arrow-up-right" size={14} color={COLORS.primary} />
          </Pressable>
        </Panel>
      </View>

      <View style={[styles.row, !twoColumns && styles.col]}>
        <Panel style={twoColumns ? styles.flex2 : styles.full}>
          <PanelHeading title="Dernières opérations" subtitle="Les mouvements validés, inscrits au journal."
            right={<Pressable onPress={() => open("historique")} style={styles.textLink}><Text style={styles.textLinkText}>Tout voir</Text><Icon name="arrow-up-right" size={14} color={COLORS.primary} /></Pressable>} />
          <AsyncContent isLoading={ops.isLoading} error={ops.error} onRetry={() => ops.refetch()} isEmpty={recent.length === 0}
            emptyTitle="Aucune opération au journal" emptyMessage="Les opérations validées apparaîtront ici.">
            <DataTable<OperationResponse>
              rows={recent}
              keyOf={(o) => o.id}
              columns={[
                { key: "m", title: "Membre", flex: 2, render: (o) => <MemberCell first={o.membreNom ?? "Mutuelle"} sub={dateTime(o.dateOperation)} id={o.membreId ?? o.id} /> },
                { key: "t", title: "Opération", flex: 1.4, render: (o) => <Badge label={humanize(o.libelle || o.type)} tone="neutral" /> },
                { key: "a", title: "Montant", flex: 1.2, align: "right", render: (o) => <AmountText text={amount(o.montant)} direction={o.sens === "ENTREE" ? "in" : o.sens === "SORTIE" ? "out" : "none"} /> },
              ]}
            />
          </AsyncContent>
          <View style={styles.tableFooter}>
            <Text style={styles.footText}>{recent.length} dernières opérations</Text>
            <View style={styles.footRight}><Icon name="shield" size={13} color={COLORS.mutedForeground} /><Text style={styles.footText}>Suivi transparent et sécurisé</Text></View>
          </View>
        </Panel>

        <View style={[twoColumns ? styles.flex1 : styles.full, { gap: 16 }]}>
          <Panel padded>
            <Text style={TYPOGRAPHY.h2}>{isReadOnly ? "Consultation rapide" : "Actions rapides"}</Text>
            <Text style={styles.sub}>Les essentiels, à portée de main.</Text>
            <View style={styles.quick}>
              {([
                ["membres", isReadOnly ? "Voir les membres" : "Ajouter un membre", "users", "mint"],
                ["epargne", isReadOnly ? "Voir l'épargne" : "Enregistrer un dépôt", "download", "blue"],
                ["prets", isReadOnly ? "Voir les emprunts" : "Demander un emprunt", "credit-card", "peach"],
                ["bilans", "Consulter les rapports", "book-open", "lavender"],
              ] as const).map(([k, l, ic, tone]) => (
                <Pressable key={k} style={({ pressed }) => [styles.quickItem, pressed && { borderColor: COLORS.primary, backgroundColor: COLORS.background }]} onPress={() => open(k)} accessibilityRole="button">
                  <View style={[styles.quickIcon, { backgroundColor: TONES[tone].bg }]}><Icon name={ic} size={18} color={TONES[tone].ink} /></View>
                  <Text style={styles.quickText}>{l}</Text>
                  <View style={styles.quickArrow}><Icon name="arrow-up-right" size={12} color={COLORS.mutedForeground} /></View>
                </Pressable>
              ))}
            </View>
          </Panel>
          <View style={styles.session}>
            <View style={styles.sessionLabel}>
              <Icon name="calendar" size={15} color={COLORS.primary} /><Text style={styles.sessionLabelText}>SESSION EN COURS</Text>
            </View>
            <Text style={styles.sessionTitle}>{prochaine ? `Réunion n° ${prochaine.numero} · ${dateTime(prochaine.dateSession)}` : exercice.data ? `Exercice du ${date(exercice.data.dateOuverture)}` : "Aucun exercice ouvert"}</Text>
            <Text style={styles.sub}>{prochaine ? (prochaine.lieu ?? "Lieu à préciser") : exercice.data?.dateFinPrevue ? `Clôture automatique le ${date(exercice.data.dateFinPrevue)}` : "Aucune réunion prévue."}</Text>
            <Pressable style={styles.sessionFoot} onPress={() => open("sessions")} accessibilityRole="link">
              <Text style={styles.footText}>Voir les sessions</Text><Icon name="arrow-up-right" size={17} color={COLORS.primary} />
            </Pressable>
          </View>
        </View>
      </View>

      <BottomNote text="Une gestion transparente, au service de tous les membres." end="Votre confiance, notre engagement." />
    </Page>
  );
}

const styles = StyleSheet.create({
  flex1: { flex: 1, minWidth: 0 },
  flex2: { flex: 1.9, minWidth: 0 },
  // Téléphone : sans flex, la carte prend la hauteur de son contenu (sinon elle est écrasée).
  full: { width: "100%", flexShrink: 0 },
  grid: { flexDirection: "row", flexWrap: "wrap", marginHorizontal: -7 },
  row: { flexDirection: "row", gap: 16, marginTop: 16, alignItems: "flex-start" },
  col: { flexDirection: "column" },
  pad: { paddingHorizontal: 21, paddingBottom: 21 },
  date: { flexDirection: "row", alignItems: "center", gap: 7 },
  dateText: { ...TYPOGRAPHY.small, color: COLORS.mutedForeground },
  sub: { ...TYPOGRAPHY.small, color: COLORS.mutedForeground, marginTop: 6 },
  caisse: { marginTop: 14 },
  caisseTop: { flexDirection: "row", alignItems: "center", gap: 8 },
  swatch: { width: 8, height: 8, borderRadius: 4 },
  caisseLabel: { ...TYPOGRAPHY.small, color: COLORS.foreground, flex: 1 },
  caisseValue: { fontFamily: FONTS.semibold, fontSize: 14, color: COLORS.foreground },
  cur: { fontFamily: FONTS.regular, fontSize: 10, color: COLORS.mutedForeground },
  debts: { marginTop: 20, borderTopWidth: 1, borderColor: COLORS.border, paddingTop: 14 },
  debtsTitle: { ...TYPOGRAPHY.smallMedium, color: COLORS.foreground },
  debtsRow: { flexDirection: "row", gap: 10, marginTop: 10, flexWrap: "wrap" },
  debt: { flex: 1, minWidth: 90, backgroundColor: COLORS.background, borderRadius: RADIUS.md, padding: 10 },
  debtLabel: { ...TYPOGRAPHY.tiny, color: COLORS.mutedForeground },
  debtValue: { fontFamily: FONTS.semibold, fontSize: 15, color: COLORS.foreground, marginTop: 3 },
  bottomLink: { flexDirection: "row", justifyContent: "center", alignItems: "center", gap: 7, borderTopWidth: 1, borderColor: COLORS.border, padding: 13, marginTop: 17, minHeight: 44 },
  bottomLinkText: { fontFamily: FONTS.medium, fontSize: 12, color: COLORS.primary },
  textLink: { flexDirection: "row", gap: 5, alignItems: "center", minHeight: 36 },
  textLinkText: { fontFamily: FONTS.medium, fontSize: 12, color: COLORS.primary },
  tableFooter: { flexDirection: "row", justifyContent: "space-between", padding: 15, gap: 10, flexWrap: "wrap" },
  footRight: { flexDirection: "row", gap: 5, alignItems: "center" },
  footText: { ...TYPOGRAPHY.tiny, color: COLORS.mutedForeground },
  quick: { flexDirection: "row", flexWrap: "wrap", gap: 10, marginTop: 18 },
  quickItem: { width: "47%", flexGrow: 1, borderWidth: 1, borderColor: COLORS.border, backgroundColor: COLORS.card, borderRadius: RADIUS.md, padding: 12, gap: 10, minHeight: 92 },
  quickIcon: { width: 32, height: 32, borderRadius: 7, alignItems: "center", justifyContent: "center" },
  quickText: { fontFamily: FONTS.medium, fontSize: 12, color: COLORS.foreground },
  quickArrow: { position: "absolute", right: 9, top: 10 },
  session: { borderWidth: 1, borderColor: COLORS.border, borderRadius: RADIUS.lg, padding: 20, backgroundColor: COLORS.secondary },
  sessionLabel: { flexDirection: "row", alignItems: "center", gap: 7 },
  sessionLabelText: { fontFamily: FONTS.semibold, fontSize: 10, letterSpacing: 1.2, color: COLORS.primary },
  sessionTitle: { fontFamily: FONTS.semibold, fontSize: 18, color: COLORS.foreground, marginTop: 14 },
  sessionFoot: { flexDirection: "row", justifyContent: "space-between", alignItems: "center", marginTop: 14, minHeight: 36 },
});
