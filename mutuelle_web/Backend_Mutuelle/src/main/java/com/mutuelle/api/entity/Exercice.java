package com.mutuelle.api.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "exercices")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Exercice {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id;

    @NotNull
    @Column(name = "date_ouverture", nullable = false)
    private LocalDateTime dateOuverture;

    @Column(name = "date_fermeture")
    private LocalDateTime dateFermeture;

    /** Date de fin prévue, fixée à la création : pas de clôture avant cette date. */
    @Column(name = "date_fin_prevue")
    private LocalDateTime dateFinPrevue;

    @NotNull
    @Column(name = "statut", nullable = false, length = 50)
    @Builder.Default
    private String statut = "en cours"; // "en cours", "ferme"
}
