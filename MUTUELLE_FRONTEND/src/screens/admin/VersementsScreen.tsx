import React, { useState } from "react";
import { StyleSheet, Text, View } from "react-native";
import { useQuery } from "@tanstack/react-query";
import {
  AmountText, AsyncContent, Badge, Banner, Button, DataTable, KeyValue, MemberCell, Modal, Panel, PanelHeading, ScreenHeader, Segmented, TextField,
} from "../../components/ui";
import { Page } from "../../components/layout/Page";
import { COLORS, TYPOGRAPHY } from "../../theme/tokens";
import { interetsApi, parametresApi, sortiesApi, versementsApi } from "../../services/api";
import { MemberPicker, parseAmount, useMembres, useOperation } from "../common";
import { SortiesPanel } from "./SortiesPanel";
import type { RaisonVersement, Versement } from "../../types";
import { STATUT_VERSEMENT_LABELS, amount, dateTime, fcfa, fullName } from "../../utils/format";
import type { IconName } from "../../components/ui/Icon";

type RaisonGeree = Exclude<RaisonVersement, "renflouement">;

const CONFIG: Record<RaisonGeree, { title: string; eyebrow: string; subtitle: string; caisse: "caisseInscriptions" | "caisseSolidarites" | "caisseEpargnes"; caisseLabel: string; action: string; icon: IconName; hint: (p?: { montantInscription: number; montantSolidarite: number }) => string | undefined }> = {
  inscription: { title: "Inscriptions", eyebrow: "ADHÉSIONS", subtitle: "Enregistrez et validez les frais d'adhésion.", caisse: "caisseInscriptions", caisseLabel: "Caisse Inscription", action: "Enregistrer une inscription", icon: "user-plus", hint: (p) => p ? `Montant d'inscription en vigueur : ${fcfa(p.montantInscription)}` : undefined },
  solidarite: { title: "Solidarité", eyebrow: "LA SOLIDARITÉ AU CŒUR DE NOTRE COMMUNAUTÉ", subtitle: "Cotisations de solidarité, payables en une ou plusieurs tranches.", caisse: "caisseSolidarites", caisseLabel: "Fonds de solidarité", action: "Enregistrer une tranche", icon: "heart", hint: (p) => p ? `Montant de solidarité en vigueur : ${fcfa(p.montantSolidarite)}` : undefined },
  epargne: { title: "Épargne", eyebrow: "GESTION DE LA MUTUELLE", subtitle: "Suivez les dépôts, les retraits et l'épargne de la communauté.", caisse: "caisseEpargnes", caisseLabel: "Épargne collective", action: "Enregistrer un dépôt", icon: "briefcase", hint: () => undefined },
};

/**
 * Versements d'une nature (inscription, solidarité, épargne) :
 * GET /api/versements?raison=…, GET /api/versements/en-attente, POST /api/versements/{raison},
 * POST /api/versements/{id}/accepter|refuser ; épargne : POST /api/sorties/demande-retrait.
 */
export default function VersementsScreen({ raison, breadcrumb }: { raison: RaisonGeree; breadcrumb: string[] }) {
  const cfg = CONFIG[raison];
  const params = useQuery({ queryKey: ["parametres"], queryFn: parametresApi.lire });
  const list = useQuery({ queryKey: ["versements", raison], queryFn: () => versementsApi.lister(raison) });
  const [vue, setVue] = useState<"attente" | "tous">("attente");
  const [form, setForm] = useState<null | "versement" | "retrait">(null);
  const [sel, setSel] = useState<Versement | null>(null);
  const op = useOperation();
  useMembres();

  const all = (list.data ?? []).slice().sort((a, b) => (b.dateVersement ?? "").localeCompare(a.dateVersement ?? ""));
  const rows = vue === "attente" ? all.filter((v) => v.statut === "en_attente") : all;

  const decide = (v: Versement, accept: boolean) => {
    setSel(null);
    op.ask({
      title: accept ? "Valider le versement" : "Refuser le versement",
      message: accept ? "Le solde concerné sera mis à jour et l'opération ajoutée à l'historique." : "Aucun solde ne sera modifié.",
      details: [{ label: "Membre", value: fullName(v.membre) }, { label: "Montant", value: fcfa(v.montant) }],
      destructive: !accept,
      run: () => (accept ? versementsApi.accepter(v.id) : versementsApi.refuser(v.id)),
      success: accept ? "Versement validé" : "Versement refusé",
    });
  };

  return (
    <Page>
      <ScreenHeader variant="stack" breadcrumb={breadcrumb} eyebrow={cfg.eyebrow} title={cfg.title} subtitle={cfg.subtitle}
        actions={op.canWrite ? <>
          {raison === "epargne" ? <Button title="Demander un retrait" icon="upload" variant="secondary" onPress={() => setForm("retrait")} /> : null}
          <Button title={cfg.action} icon="plus" onPress={() => setForm("versement")} />
        </> : <Badge label="Lecture seule" tone="info" />} />
      <Banner icon={cfg.icon} eyebrow={cfg.caisseLabel} title={params.data ? fcfa(params.data[cfg.caisse]) : params.isLoading ? "…" : "—"} text={cfg.hint(params.data ?? undefined)} />

      <Panel style={{ marginTop: 16 }}>
        <PanelHeading title={raison === "epargne" ? "Mouvements d'épargne" : raison === "solidarite" ? "Contributions de solidarité" : "Paiements d'inscription"}
          subtitle="Derniers versements enregistrés."
          right={<Segmented value={vue} onChange={(v) => setVue(v as "attente" | "tous")} options={[{ value: "attente", label: "À valider" }, { value: "tous", label: "Tous" }]} />} />
        <AsyncContent isLoading={list.isLoading} error={list.error} onRetry={() => list.refetch()} isEmpty={rows.length === 0}
          emptyTitle={vue === "attente" ? "Aucun versement en attente" : "Aucun versement enregistré"}>
          <DataTable<Versement>
            rows={rows} keyOf={(v) => v.id} onRowPress={setSel}
            columns={[
              { key: "m", title: "Membre", flex: 2, render: (v) => <MemberCell first={v.membre?.prenom} last={v.membre?.nom} sub={dateTime(v.dateVersement)} id={v.membre?.id} /> },
              { key: "a", title: "Montant", flex: 1.2, align: "right", render: (v) => <AmountText text={amount(v.montant)} direction="in" /> },
              { key: "s", title: "Statut", flex: 1, render: (v) => <Badge label={STATUT_VERSEMENT_LABELS[v.statut] ?? v.statut} tone={v.statut === "accepte" ? "good" : "warning"} /> },
            ]}
          />
        </AsyncContent>
      </Panel>

      {raison === "epargne" ? <InteretsPanel /> : null}

      {raison === "epargne" ? <SortiesPanel title="Retraits d'épargne" subtitle="Demandes de retrait et décisions." filter={(s) => s.raison === "retrait"} /> : null}

      {sel ? (
        <Modal visible title="Versement" onClose={() => setSel(null)}>
          <KeyValue label="Membre" value={fullName(sel.membre)} />
          <KeyValue label="Montant" value={fcfa(sel.montant)} strong />
          <KeyValue label="Date" value={dateTime(sel.dateVersement)} />
          <KeyValue label="Statut" value={STATUT_VERSEMENT_LABELS[sel.statut] ?? sel.statut} />
          {sel.description ? <KeyValue label="Description" value={sel.description} /> : null}
          {sel.statut === "en_attente" && op.canWrite ? (
            <View style={styles.actions}>
              <Button title="Refuser" variant="secondary" onPress={() => decide(sel, false)} style={{ flex: 1 }} />
              <Button title="Valider" icon="check" onPress={() => decide(sel, true)} style={{ flex: 1 }} />
            </View>
          ) : null}
        </Modal>
      ) : null}

      {form ? (
        <AmountForm
          title={form === "retrait" ? "Demande de retrait" : cfg.action}
          hint={form === "retrait" ? "Le retrait est accepté dans la limite de l'épargne disponible." : cfg.hint(params.data ?? undefined)}
          onClose={() => setForm(null)}
          onSubmit={(membreId, montant, nom) => {
            setForm(null);
            op.ask({
              title: form === "retrait" ? "Demander le retrait" : cfg.action,
              message: form === "retrait" ? "La demande sera soumise aux validations." : "Le versement sera enregistré en attente de validation.",
              details: [{ label: "Membre", value: nom }, { label: "Montant", value: fcfa(montant) }],
              run: () => form === "retrait" ? sortiesApi.demandeRetrait(membreId, montant)
                : raison === "inscription" ? versementsApi.inscription(membreId, montant)
                : raison === "solidarite" ? versementsApi.solidarite(membreId, montant) : versementsApi.epargne(membreId, montant),
              success: form === "retrait" ? "Demande de retrait enregistrée" : "Versement enregistré",
              successMessage: "Il apparaît dans la liste « À valider ».",
            });
          }}
        />
      ) : null}
      {op.element}
    </Page>
  );
}

/**
 * Intérêts de l'épargne (réunion §3.7) : les 3 % retenus sur les emprunts sont répartis chaque mois entre
 * les épargnants, au prorata ; l'intérêt est ajouté à l'épargne (capitalisé). Seule la partie entière est
 * créditée, le reste demeure dans la caisse d'épargne. La répartition est aussi automatique chaque jour.
 */
const InteretsPanel: React.FC = () => {
  const q = useQuery({ queryKey: ["interets"], queryFn: interetsApi.etat });
  const op = useOperation();
  const reps = q.data?.repartitions ?? [];
  return (
    <Panel style={{ marginTop: 16 }}>
      <PanelHeading title="Intérêts de l'épargne" subtitle={`En attente de répartition : ${fcfa(q.data?.interetsARepartir)}`}
        right={op.canWrite ? <Button title="Répartir le mois écoulé" icon="percent" variant="secondary" onPress={() => op.ask({
          title: "Répartir les intérêts", message: "Les intérêts en attente sont répartis entre les épargnants, au prorata de leur épargne. Un mois n'est jamais réparti deux fois.",
          run: interetsApi.repartir, success: "Intérêts répartis" })} /> : undefined} />
      <AsyncContent isLoading={q.isLoading} error={q.error} onRetry={() => q.refetch()} isEmpty={reps.length === 0} emptyTitle="Aucune répartition pour le moment">
        <DataTable
          rows={reps} keyOf={(r) => r.id}
          columns={[
            { key: "m", title: "Mois", flex: 1, render: (r) => r.mois },
            { key: "t", title: "À répartir", flex: 1, align: "right", render: (r) => <AmountText text={amount(r.montant)} /> },
            { key: "d", title: "Distribué", flex: 1, align: "right", render: (r) => <AmountText text={amount(r.distribue)} direction="in" /> },
            { key: "r", title: "Reste en caisse", flex: 1, align: "right", render: (r) => <AmountText text={amount(r.reliquat)} /> },
            { key: "n", title: "Épargnants", flex: 0.8, align: "right", render: (r) => String(r.nbBeneficiaires) },
          ]}
        />
      </AsyncContent>
      {op.element}
    </Panel>
  );
};

/** Formulaire membre + montant (validation de saisie uniquement ; les règles sont vérifiées par le serveur). */
export const AmountForm: React.FC<{ title: string; hint?: string; onClose: () => void; onSubmit: (membreId: string, montant: number, nom: string) => void; amountLabel?: string }> = ({ title, hint, onClose, onSubmit, amountLabel = "Montant (FCFA)" }) => {
  const membres = useMembres();
  const [membreId, setMembreId] = useState("");
  const [raw, setRaw] = useState("");
  const [err, setErr] = useState<string | null>(null);
  const submit = () => {
    const n = parseAmount(raw);
    if (!membreId) return setErr("Choisissez un membre.");
    if (n === null) return setErr("Saisissez un montant positif.");
    onSubmit(membreId, n, fullName(membres.data?.find((m) => m.id === membreId)));
  };
  return (
    <Modal visible title={title} onClose={onClose}>
      {hint ? <Text style={styles.muted}>{hint}</Text> : null}
      <MemberPicker value={membreId} onChange={setMembreId} />
      <TextField label={amountLabel} value={raw} onChangeText={setRaw} keyboardType="numeric" placeholder="Ex. 150000" error={err} />
      <Button title="Vérifier" iconRight="arrow-up-right" onPress={submit} fullWidth style={{ marginTop: 22 }} />
    </Modal>
  );
};

const styles = StyleSheet.create({
  actions: { flexDirection: "row", gap: 10, marginTop: 20 },
  muted: { ...TYPOGRAPHY.small, color: COLORS.mutedForeground },
});
