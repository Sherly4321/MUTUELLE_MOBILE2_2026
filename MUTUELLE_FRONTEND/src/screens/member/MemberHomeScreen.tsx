import React from "react";
import { StyleSheet, Text, View } from "react-native";
import { useNavigation } from "@react-navigation/native";
import { NativeStackNavigationProp } from "@react-navigation/native-stack";
import { useQuery } from "@tanstack/react-query";
import { AsyncContent, Badge, Banner, BottomNote, Button, Icon, KeyValue, Panel, PanelHeading, ScreenHeader, StatCard, toneForEtat } from "../../components/ui";
import { SuiviAnnuelPanel } from "../shared/SuiviAnnuelPanel";
import { Page } from "../../components/layout/Page";
import { COLORS, TYPOGRAPHY } from "../../theme/tokens";
import { useResponsive } from "../../theme/useResponsive";
import { membresApi, operationsApi, exercicesApi, sessionsApi } from "../../services/api";
import { useSession } from "../../session/SessionContext";
import { OperationsTable } from "../shared/OperationsTable";
import type { AppStackParamList } from "../../navigation/types";
import { amount, date, dateTime, etatLabel, fcfa } from "../../utils/format";

/**
 * Espace membre (mon-espace du design) : GET /api/membres/{id}, /solde-total, /dettes, /prets,
 * GET /api/operations/membre/{id}. Le membre fait ses demandes (emprunt, retrait, aide) depuis « Mes demandes ».
 */
export default function MemberHomeScreen() {
  const navigation = useNavigation<NativeStackNavigationProp<AppStackParamList>>();
  const { user } = useSession();
  const { statColumns, twoColumns } = useResponsive();
  const id = user?.membreId ?? "";
  const me = useQuery({ queryKey: ["membre", id], queryFn: () => membresApi.lire(id), enabled: !!id });
  const solde = useQuery({ queryKey: ["solde", id], queryFn: () => membresApi.soldeTotal(id), enabled: !!id });
  const dettes = useQuery({ queryKey: ["dettes", id], queryFn: () => membresApi.dettes(id), enabled: !!id });
  const prets = useQuery({ queryKey: ["prets", "membre", id], queryFn: () => membresApi.prets(id), enabled: !!id });
  const exerciceEnCours = useQuery({ queryKey: ["exercice-en-cours"], queryFn: exercicesApi.enCours, retry: 0 });
  const sessions = useQuery({ queryKey: ["sessions", "en-cours"], queryFn: () => sessionsApi.lister(), retry: 0, enabled: !!exerciceEnCours.data });
  const prochaine = (sessions.data ?? []).find((x) => x.statut === "PREVUE" && new Date(x.dateSession).getTime() >= Date.now());
  const ops = useQuery({ queryKey: ["operations", "membre", id], queryFn: () => operationsApi.duMembre(id), enabled: !!id });
  const enCours = (prets.data ?? []).find((p) => p.statut !== "rembourse");
  const recent = (ops.data ?? []).slice().sort((a, b) => (b.dateOperation ?? "").localeCompare(a.dateOperation ?? "")).slice(0, 5);

  return (
    <Page>
      <ScreenHeader breadcrumb={["Espace membre", "Mon tableau de bord"]} eyebrow="MON ESPACE PERSONNEL" live
        title={`Bonjour, ${user?.firstName ?? ""} ✦`} subtitle="Votre épargne, vos contributions et vos projets, en toute clarté."
        actions={<>
          {me.data?.etat ? <Badge label={`Membre ${etatLabel(me.data.etat).toLowerCase()}`} tone={toneForEtat(me.data.etat)} /> : null}
          <Button title="Faire une demande" icon="send" onPress={() => navigation.navigate("Demandes")} />
        </>} />
      {me.data?.etat === "Inactif" ? (
        <Banner icon="alert-octagon" eyebrow="Inscription caduque" title="Votre compte est inactif."
          text={me.data.messageEtat ?? "Contactez l'administrateur pour régler vos dettes."} />
      ) : (
        <Banner title="Votre solidarité fait la différence." text="Merci de contribuer à l'avenir de notre communauté." />
      )}

      <AsyncContent isLoading={solde.isLoading || dettes.isLoading} error={solde.error || dettes.error} onRetry={() => { solde.refetch(); dettes.refetch(); }}>
        <View style={[styles.grid, { marginTop: 22 }]}>
          {[
            <StatCard key="e" label="Mon épargne" value={amount(solde.data?.epargne)} icon="briefcase" tone="mint" trend={`Dont intérêts : ${amount(solde.data?.interet)} FCFA`} sub="Intérêts répartis chaque mois et ajoutés à l'épargne" neutral />,
            <StatCard key="p" label="Mon emprunt en cours" value={amount(enCours?.montantARembourser ?? 0)} icon="credit-card" tone="blue"
              trend={enCours ? `Échéance le ${date(enCours.dateEcheance)}` : "Aucun emprunt"} sub={enCours ? `Prêt de ${fcfa(enCours.montant)}` : "Vous n'avez pas d'emprunt en cours"} neutral />,
            <StatCard key="d" label="Ce que je dois" value={amount(dettes.data?.total)} icon="alert-circle" tone="peach" trend="Solidarité, renflouement, emprunt" sub="Montant total dû" neutral />,
          ].map((c, i) => <View key={i} style={{ width: `${100 / Math.min(3, statColumns)}%`, padding: 7 }}>{c}</View>)}
        </View>
      </AsyncContent>

      <View style={[styles.row, !twoColumns && { flexDirection: "column" }]}>
        <Panel style={twoColumns ? { flex: 1.8, minWidth: 0 } : styles.stacked}>
          <PanelHeading title="Mon historique" subtitle="Mes dernières opérations validées."
            right={<Text style={styles.link} onPress={() => navigation.navigate("Historique")}>Tout voir</Text>} />
          <AsyncContent isLoading={ops.isLoading} error={ops.error} onRetry={() => ops.refetch()} isEmpty={recent.length === 0}
            emptyTitle="Aucune opération pour le moment">
            <OperationsTable rows={recent} showMember={false} allowDetail={false} />
          </AsyncContent>
        </Panel>
        <Panel padded style={twoColumns ? { flex: 1, minWidth: 0 } : styles.stacked}>
          <Icon name="shield" size={26} color={COLORS.primary} />
          <Text style={[TYPOGRAPHY.h2, { marginTop: 16 }]}>Ce que je dois</Text>
          <KeyValue label="Solidarité" value={me.data?.solidaritePayee ? "Payée" : `Reste ${fcfa(dettes.data?.detteSolidarite)}`} />
          <KeyValue label="Renflouement" value={(dettes.data?.detteRenflouement ?? 0) > 0 ? `Reste ${fcfa(dettes.data?.detteRenflouement)}` : "À jour"} />
          <KeyValue label="Emprunt" value={fcfa(dettes.data?.detteEmprunt)} />
          {(dettes.data?.detteInscription ?? 0) > 0 ? <KeyValue label="Inscription" value={`Reste ${fcfa(dettes.data?.detteInscription)}`} /> : null}
          <KeyValue label="Total" value={fcfa(dettes.data?.total)} strong />
          <Text style={[styles.muted, { marginTop: 10 }]}>Pour recevoir une aide : solidarité payée en entier et aucun renflouement dû.</Text>
          <View style={styles.session}>
            <Text style={styles.muted}>Prochaine réunion</Text>
            <Text style={[styles.muted, { color: COLORS.foreground }]}>{prochaine ? `${dateTime(prochaine.dateSession)}${prochaine.lieu ? ` · ${prochaine.lieu}` : ""}` : "—"}</Text>
          </View>
        </Panel>
      </View>
      {exerciceEnCours.data ? <SuiviAnnuelPanel style={{ marginTop: 16 }} exerciceId={exerciceEnCours.data.id} membreId={id} /> : null}
      <BottomNote text="Votre espace personnel : vos informations sont à jour à chaque ouverture." />
    </Page>
  );
}

const styles = StyleSheet.create({
  // Téléphone : carte empilée, sans flex, pour qu'elle prenne toute la hauteur de son contenu.
  stacked: { width: "100%", flexShrink: 0 },
  grid: { flexDirection: "row", flexWrap: "wrap", marginHorizontal: -7 },
  row: { flexDirection: "row", gap: 16, marginTop: 16, alignItems: "flex-start" },
  link: { fontFamily: "Inter-Medium", fontSize: 12, color: COLORS.primary, padding: 8 },
  muted: { ...TYPOGRAPHY.small, color: COLORS.mutedForeground },
  session: { flexDirection: "row", justifyContent: "space-between", alignItems: "center", marginTop: 16 },
});
