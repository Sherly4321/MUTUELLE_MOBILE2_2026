import React, { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { Badge, ScreenHeader, Select } from "../../components/ui";
import { Page } from "../../components/layout/Page";
import { exercicesApi } from "../../services/api";
import { SessionsPanel } from "../shared/SessionsPanel";
import { date } from "../../utils/format";

/** Sessions (lot 11) : réunions mensuelles de l'exercice en cours, et celles des exercices passés. */
export default function SessionsScreen({ breadcrumb }: { breadcrumb: string[] }) {
  const list = useQuery({ queryKey: ["exercices"], queryFn: exercicesApi.lister });
  const rows = (list.data ?? []).slice().sort((a, b) => (b.dateOuverture ?? "").localeCompare(a.dateOuverture ?? ""));
  const [choix, setChoix] = useState("");
  const enCours = rows.find((e) => e.statut === "en cours");
  const exercice = rows.find((e) => e.id === choix) ?? enCours ?? rows[0];
  return (
    <Page>
      <ScreenHeader variant="stack" breadcrumb={breadcrumb} eyebrow="EXERCICES & SESSIONS" title="Sessions"
        subtitle="Les réunions mensuelles de la mutuelle : date, lieu, état et notes."
        actions={exercice ? <Badge label={exercice.statut === "en cours" ? "Exercice en cours" : "Exercice clôturé"} tone={exercice.statut === "en cours" ? "good" : "neutral"} /> : undefined} />
      <Select label="Exercice" value={exercice?.id ?? ""} onChange={setChoix} placeholder="Choisir un exercice…"
        options={rows.map((e) => ({ value: e.id, label: `Du ${date(e.dateOuverture)} au ${date(e.dateFinPrevue)}${e.statut === "en cours" ? " (en cours)" : ""}` }))} />
      {exercice ? <SessionsPanel key={exercice.id} exerciceId={exercice.id} modifiable={exercice.statut === "en cours"} style={{ marginTop: 16 }} /> : null}
    </Page>
  );
}
