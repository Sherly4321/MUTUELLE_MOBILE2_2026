package com.mutuelle.api.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.math.BigDecimal;

@Entity
@Table(name = "parametres_generaux")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ParametresGeneraux {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false, length = 36)
    private String id;

    @NotNull(message = "Le montant d'inscription est obligatoire")
    @DecimalMin(value = "0.0", inclusive = true, message = "Le montant d'inscription doit être positif")
    @Column(name = "montant_inscription", nullable = false, precision = 15, scale = 2)
    private BigDecimal montantInscription;

    @NotNull(message = "La mensualité de renflouement est obligatoire")
    @DecimalMin(value = "0.0", inclusive = true, message = "La mensualité de renflouement doit être positive")
    @Column(name = "mensualite_renflouement", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal mensualiteRenflouement = new BigDecimal("45000.00");

    @NotNull(message = "Le nombre de mois de renflouement est obligatoire")
    @Min(value = 1, message = "Le nombre de mois de renflouement doit être au moins 1")
    @Max(value = 24, message = "Le nombre de mois de renflouement ne peut pas dépasser 24")
    @Column(name = "nb_mois_renflouement", nullable = false)
    @Builder.Default
    private Integer nbMoisRenflouement = 12;

    @NotNull(message = "Le complément de renflouement est obligatoire")
    @DecimalMin(value = "0.0", inclusive = true, message = "Le complément de renflouement doit être positif")
    @Column(name = "complement_renflouement", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal complementRenflouement = new BigDecimal("60000.00");

    @NotNull(message = "Le forfait de renflouement est obligatoire")
    @DecimalMin(value = "0.0", inclusive = true, message = "Le forfait de renflouement doit être positif")
    @Column(name = "forfait_renflouement", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal forfaitRenflouement = new BigDecimal("150000.00");

    @NotNull(message = "Le montant de solidarité est obligatoire")
    @DecimalMin(value = "0.0", inclusive = true, message = "Le montant de solidarité doit être positif")
    @Column(name = "montant_solidarite", nullable = false, precision = 15, scale = 2)
    private BigDecimal montantSolidarite;

    /**
     * Montant total à renflouer dans la caisse d'inscription à l'ouverture d'exercice :
     * (mensualité × nb mois) + complément + forfait.
     */
    public BigDecimal getMontantRenflouementInscription() {
        BigDecimal mensuel = mensualiteRenflouement != null ? mensualiteRenflouement : BigDecimal.ZERO;
        int mois = nbMoisRenflouement != null ? nbMoisRenflouement : 12;
        BigDecimal complement = complementRenflouement != null ? complementRenflouement : BigDecimal.ZERO;
        BigDecimal forfait = forfaitRenflouement != null ? forfaitRenflouement : BigDecimal.ZERO;
        return mensuel.multiply(BigDecimal.valueOf(mois)).add(complement).add(forfait);
    }

    @NotNull(message = "Le taux d'intérêt des emprunts est obligatoire")
    @DecimalMin(value = "0.0", inclusive = true, message = "Le taux d'intérêt doit être positif")
    @Column(name = "taux_interet_emprunts", nullable = false, precision = 5, scale = 4)
    private BigDecimal tauxInteretEmprunts;

    @NotNull(message = "Le montant de pénalité de retard est obligatoire")
    @DecimalMin(value = "0.0", inclusive = true, message = "Le montant de pénalité de retard doit être positif")
    @Column(name = "montant_penalite_retard", nullable = false, precision = 15, scale = 2)
    private BigDecimal montantPenaliteRetard;

    @NotNull(message = "Le facteur d'emprunt est obligatoire")
    @Min(value = 1, message = "Le facteur d'emprunt doit être supérieur ou égal à 1")
    @Column(name = "facteur_emprunt", nullable = false)
    private Integer facteurEmprunt;

    @NotNull(message = "La durée maximale d'un emprunt est obligatoire")
    @Min(value = 1, message = "La durée maximale d'un emprunt doit être supérieure ou égale à 1 mois")
    @Column(name = "duree_maximale_emprunt", nullable = false)
    @Builder.Default
    private Integer dureeMaximaleEmprunt = 3;

    @NotNull(message = "La caisse des inscriptions est obligatoire")
    @DecimalMin(value = "0.0", inclusive = true, message = "La caisse des inscriptions doit être positive")
    @Column(name = "caisse_inscriptions", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal caisseInscriptions = BigDecimal.ZERO;

    @NotNull(message = "La caisse des solidarités est obligatoire")
    @DecimalMin(value = "0.0", inclusive = true, message = "La caisse des solidarités doit être positive")
    @Column(name = "caisse_solidarites", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal caisseSolidarites = BigDecimal.ZERO;

    @NotNull(message = "La caisse des épargnes est obligatoire")
    @DecimalMin(value = "0.0", inclusive = true, message = "La caisse des épargnes doit être positive")
    @Column(name = "caisse_epargnes", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal caisseEpargnes = BigDecimal.ZERO;

    /** Intérêts retenus sur les emprunts, en attente de la répartition mensuelle. */
    @Column(name = "interets_a_repartir", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal interetsARepartir = BigDecimal.ZERO;

    @Column(name = "singleton_guard", nullable = false, unique = true)
    @Builder.Default
    private Byte singletonGuard = 1;

    /** Thème de la mutuelle (lot 10) : palette choisie par la secrétaire générale. */
    @Column(name = "theme_palette", nullable = false, length = 30)
    @Builder.Default
    private String themePalette = "orange";

    /** Couleur principale #RRGGBB quand la palette est « personnalise ». */
    @Column(name = "theme_primaire", length = 7)
    private String themePrimaire;
}
