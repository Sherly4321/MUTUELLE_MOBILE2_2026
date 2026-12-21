import React, { useCallback, useState } from "react";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { membresApi } from "../services/api";
import { ROLE_LABELS, useSession } from "../session/SessionContext";
import { ConfirmDialog, Option, Select, SuccessModal, useServerError } from "../components/ui";
import type { Membre } from "../types";
import { fullName } from "../utils/format";

/** Liste des membres (cache partagé). */
export function useMembres() {
  return useQuery({ queryKey: ["membres"], queryFn: membresApi.lister });
}

export const membreOptions = (membres?: Membre[]): Option[] =>
  (membres ?? []).map((m) => ({ value: m.id, label: fullName(m), sub: m.couriel }));

/** Sélecteur de membre (liste du serveur, avec recherche). */
export const MemberPicker: React.FC<{ value: string; onChange: (v: string) => void; label?: string }> = ({ value, onChange, label = "Membre" }) => {
  const q = useMembres();
  return <Select label={label} value={value} onChange={onChange} options={membreOptions(q.data)} placeholder={q.isLoading ? "Chargement des membres…" : "Choisir un membre"} />;
};

/**
 * Chaîne d'écriture commune : garde de rôle → confirmation → appel → relecture → succès.
 * Le Président (lecture seule) reçoit « Droit insuffisant » ; aucune écriture n'est émise.
 */
export function useOperation() {
  const qc = useQueryClient();
  const { user, isReadOnly } = useSession();
  const { showError, showReadOnly, showInvalid, errorElement } = useServerError();
  const [pending, setPending] = useState<null | {
    title: string; message?: string; details?: { label: string; value: string }[]; destructive?: boolean;
    /** Verbe du bouton de confirmation ; par défaut, le titre de l'opération (ex. « Valider le versement »). */
    confirmLabel?: string;
    run: () => Promise<unknown>; success: string; successMessage?: string;
    /** Appelé avec la réponse du serveur, après succès (ex. afficher les identifiants générés). */
    onDone?: (result: unknown) => void;
  }>(null);
  const [busy, setBusy] = useState(false);
  const [done, setDone] = useState<null | { title: string; message?: string }>(null);

  const ask = useCallback((op: NonNullable<typeof pending>) => {
    if (isReadOnly) { showReadOnly(user ? ROLE_LABELS[user.role] : undefined); return; }
    setPending(op);
  }, [isReadOnly, showReadOnly, user]);

  const confirm = async () => {
    if (!pending) return;
    setBusy(true);
    try {
      const result = await pending.run();
      await qc.invalidateQueries();
      const serverMessage = result && typeof result === "object" && typeof (result as { message?: unknown }).message === "string"
        ? (result as { message: string }).message : undefined;
      const queued = !!(result && typeof result === "object" && (result as { queued?: unknown }).queued);
      if (queued) {
        // Hors ligne : la demande attend le retour du réseau (voir src/offline/outbox.ts).
        setDone({ title: "Enregistré hors ligne", message: serverMessage });
      } else if (pending.onDone) {
        pending.onDone(result);
      } else {
        setDone({ title: pending.success, message: pending.successMessage ?? serverMessage });
      }
      setPending(null);
    } catch (e) {
      setPending(null);
      showError(e, `${pending.title} impossible`);
    } finally {
      setBusy(false);
    }
  };

  const element = (
    <>
      <ConfirmDialog visible={!!pending} title={pending?.title ?? ""} message={pending?.message} details={pending?.details}
        confirmLabel={pending ? pending.confirmLabel ?? (pending.title.length <= 28 ? pending.title : "Confirmer") : undefined}
        destructive={pending?.destructive} loading={busy} onCancel={() => setPending(null)} onConfirm={confirm} />
      <SuccessModal visible={!!done} title={done?.title ?? ""} message={done?.message} onClose={() => setDone(null)} />
      {errorElement}
    </>
  );
  return { ask, element, canWrite: !isReadOnly, showInvalid };
}

/** Lecture d'un montant saisi (validation de saisie uniquement). */
export const parseAmount = (raw: string): number | null => {
  const n = Number(raw.replace(/\s/g, "").replace(",", "."));
  return Number.isFinite(n) && n > 0 ? n : null;
};
