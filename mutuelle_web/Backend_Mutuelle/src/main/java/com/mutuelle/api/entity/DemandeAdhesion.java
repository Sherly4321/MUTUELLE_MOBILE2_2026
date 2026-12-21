package com.mutuelle.api.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Demande d'adhésion soumise par un candidat depuis le lien public (Bilan réunion §3.11).
 * Le candidat ne devient membre que lorsque le secrétaire général valide la demande.
 */
@Entity
@Table(name = "demandes_adhesion")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DemandeAdhesion {

    @Id
    @Column(name = "id", length = 36, nullable = false, updatable = false)
    private String id;

    @NotNull
    @Column(name = "nom", nullable = false)
    private String nom;

    @Column(name = "prenom")
    private String prenom;

    @NotNull
    @Column(name = "couriel", nullable = false)
    private String couriel;

    @NotNull
    @Column(name = "telephone", nullable = false, length = 30)
    private String telephone;

    @Column(name = "message", length = 500)
    private String message;

    /** Membre qui parraine le candidat (facultatif). */
    @Column(name = "parrain_id", length = 36)
    private String parrainId;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "statut", nullable = false, length = 20)
    private StatutAdhesion statut;

    @Column(name = "motif_rejet", length = 500)
    private String motifRejet;

    /** Membre créé à la validation. */
    @Column(name = "membre_id", length = 36)
    private String membreId;

    @NotNull
    @Column(name = "date_demande", nullable = false)
    private LocalDateTime dateDemande;

    @Column(name = "date_traitement")
    private LocalDateTime dateTraitement;

    /** Nom du parrain, pour l'affichage (non enregistré). */
    @Transient
    private String parrainNom;
}
