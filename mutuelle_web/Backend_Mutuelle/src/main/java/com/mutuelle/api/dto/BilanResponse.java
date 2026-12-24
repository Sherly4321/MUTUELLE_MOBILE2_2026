package com.mutuelle.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Bilan calculé par le serveur (Contrat API-02 §6.9 et §8).
 *
 * <p>Trois portées partagent la même enveloppe : {@code global},
 * {@code exercice} et {@code session}. Les blocs sans objet pour une portée
 * restent {@code null} plutôt que d'être remplis par une valeur neutre.</p>
 *
 * <p>Règle de cohérence vérifiée par les tests : les totaux d'entrées et de
 * sorties sont exactement la somme des écritures du journal sur la période.</p>
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BilanResponse {

    /** global, exercice ou session. */
    private String portee;

    /** Identifiant de l'exercice ou de la session ; {@code null} en portée globale. */
    private String porteeId;

    /** Libellé lisible de la portée, dérivé des données réelles. */
    private String porteeLibelle;

    private Periode periode;

    /** Ventilation des écritures par nature, entrées et sorties confondues. */
    private List<LigneNature> natures;

    private BigDecimal totalEntrees;

    private BigDecimal totalSorties;

    /** totalEntrees − totalSorties sur la période. */
    private BigDecimal resultat;

    /** Soldes des caisses lus dans les paramètres généraux ; portée globale. */
    private Caisses caisses;

    /** Trésor de la mutuelle : cumul des épargnes ; portée globale. */
    private Tresor tresor;

    /** Dettes agrégées des membres ; portées globale et exercice. */
    private Dettes dettes;

    /** Effectifs ; portée globale. */
    private Effectifs effectifs;

    /** Prêts en cours ; portée globale. */
    private PretsEnCours pretsEnCours;

    /** Agapè, aides et intérêts d'une session ; portée session. */
    private Session session;

    /** Horodatage du calcul, pour l'export imprimable. */
    private LocalDateTime calculeLe;

    /**
     * Période couverte. Les bornes proviennent des écritures réellement
     * enregistrées, ou des dates de l'exercice ; elles restent {@code null}
     * si le journal est vide pour la portée.
     */
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Periode {
        private LocalDateTime debut;
        private LocalDateTime fin;
    }

    /** Une nature d'opération et son cumul sur la période. */
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class LigneNature {
        /** Valeur de TypeOperation. */
        private String type;
        /** ENTREE ou SORTIE. */
        private String sens;
        private BigDecimal montant;
        private long nombre;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Caisses {
        private BigDecimal inscription;
        private BigDecimal solidarite;
        private BigDecimal epargne;
        private BigDecimal total;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Tresor {
        /** Cumul des épargnes individuelles. */
        private BigDecimal totalEpargnes;
        /** Cumul des intérêts acquis par les membres. */
        private BigDecimal totalInterets;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Dettes {
        private BigDecimal detteInscription;
        private BigDecimal detteSolidarite;
        private BigDecimal detteRenflouement;
        private BigDecimal detteEmprunt;
        private BigDecimal total;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Effectifs {
        private long total;
        private long actifs;
        private long inactifs;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class PretsEnCours {
        private long nombre;
        private BigDecimal montantTotal;
        private BigDecimal resteDu;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Session {
        private BigDecimal agapePreleve;
        private BigDecimal aidesVersees;
        private BigDecimal interetsAccumules;
        private BigDecimal interetsRedistribues;
    }
}
