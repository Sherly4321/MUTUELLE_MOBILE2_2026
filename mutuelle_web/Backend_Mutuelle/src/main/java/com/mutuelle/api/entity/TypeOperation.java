package com.mutuelle.api.entity;

/**
 * Nature d'une écriture du journal des opérations (lot L16).
 *
 * <p>Les valeurs reprennent les catégories du programme PB-02 §11.5 :
 * versement, retrait, aide, prêt, remboursement, agapè, intérêt, pénalité
 * et renflouement. La catégorie « versement » est éclatée en
 * {@link #INSCRIPTION}, {@link #SOLIDARITE} et {@link #EPARGNE} car le
 * besoin BF-21 exige que les trois dettes soient exposées sans confusion
 * entre elles.</p>
 *
 * <p>Toute valeur ajoutée ici doit l'être aussi dans la contrainte
 * {@code chk_operations_type} de la migration V23.</p>
 */
public enum TypeOperation {

    /** Paiement du droit d'adhésion, porté en caisse Inscription. */
    INSCRIPTION(SensOperation.ENTREE, CaisseOperation.INSCRIPTION),

    /** Tranche de solidarité, portée en caisse Solidarité. */
    SOLIDARITE(SensOperation.ENTREE, CaisseOperation.SOLIDARITE),

    /** Dépôt d'épargne, porté en caisse Épargne. */
    EPARGNE(SensOperation.ENTREE, CaisseOperation.EPARGNE),

    /** Retrait d'épargne, décaissé depuis la caisse Épargne. */
    RETRAIT(SensOperation.SORTIE, CaisseOperation.EPARGNE),

    /** Emprunt décaissé : la caisse Épargne finance exclusivement les prêts. */
    PRET(SensOperation.SORTIE, CaisseOperation.EPARGNE),

    /** Remboursement validé d'un prêt, réintégré en caisse Épargne. */
    REMBOURSEMENT(SensOperation.ENTREE, CaisseOperation.EPARGNE),

    /** Assistance versée à un membre éligible, sur la caisse Solidarité. */
    AIDE(SensOperation.SORTIE, CaisseOperation.SOLIDARITE),

    /** Agapè prélevé sur la caisse Inscription à chaque session. */
    AGAPE(SensOperation.SORTIE, CaisseOperation.INSCRIPTION),

    /** Intérêt retenu sur un emprunt (3 %), en attente de redistribution. */
    INTERET(SensOperation.ENTREE, CaisseOperation.EPARGNE),

    /**
     * Pénalité de retard : ajoutée au montant à rembourser de l'emprunt échu
     * (à l'échéance puis tous les 3 mois tant qu'il n'est pas remboursé).
     * Somme due à la mutuelle, comptée en gain comme {@link #INTERET}.
     */
    PENALITE(SensOperation.ENTREE, CaisseOperation.EPARGNE),

    /**
     * Paiement d'un renflouement de fin d'exercice. Le paiement est ventilé :
     * la part « assistances » est portée en caisse Solidarité, la part
     * « fonctionnement » en caisse Inscription (caisse précisée à l'écriture).
     */
    RENFLOUEMENT(SensOperation.ENTREE, CaisseOperation.INSCRIPTION),

    /** Prime du bureau ou autre dépense de fonctionnement, sur la caisse Inscription. */
    DEPENSE_FONCTIONNEMENT(SensOperation.SORTIE, CaisseOperation.INSCRIPTION);

    private final SensOperation sensParDefaut;
    private final CaisseOperation caisseParDefaut;

    TypeOperation(SensOperation sensParDefaut, CaisseOperation caisseParDefaut) {
        this.sensParDefaut = sensParDefaut;
        this.caisseParDefaut = caisseParDefaut;
    }

    /** Sens comptable attendu pour ce type d'écriture. */
    public SensOperation getSensParDefaut() {
        return sensParDefaut;
    }

    /** Caisse mouvementée par ce type d'écriture (règle métier 4.3.4). */
    public CaisseOperation getCaisseParDefaut() {
        return caisseParDefaut;
    }
}
