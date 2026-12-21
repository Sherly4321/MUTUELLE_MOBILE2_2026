package com.mutuelle.api.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Part de renflouement d'un membre pour un exercice clôturé.
 * La part « solidarité » réalimente la caisse de solidarité, la part
 * « inscription » la caisse d'inscription. Aucune pénalité de retard.
 */
@Entity
@Table(name = "renflouements")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Renflouement {

    @Id
    @Column(name = "id", length = 36, nullable = false, updatable = false)
    private String id;

    @NotNull
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "membre_id", nullable = false)
    private Membre membre;

    @NotNull
    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "exercice_id", nullable = false)
    private Exercice exercice;

    @Column(name = "part_solidarite", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal partSolidarite = BigDecimal.ZERO;

    @Column(name = "part_inscription", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal partInscription = BigDecimal.ZERO;

    @Column(name = "paye_solidarite", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal payeSolidarite = BigDecimal.ZERO;

    @Column(name = "paye_inscription", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal payeInscription = BigDecimal.ZERO;

    @NotNull
    @Column(name = "date_calcul", nullable = false)
    private LocalDateTime dateCalcul;

    public BigDecimal getResteSolidarite() {
        return partSolidarite.subtract(payeSolidarite);
    }

    public BigDecimal getResteInscription() {
        return partInscription.subtract(payeInscription);
    }

    public BigDecimal getReste() {
        return getResteSolidarite().add(getResteInscription());
    }

    /** Identifiant de l'exercice, exposé à la place de l'entité (chargée paresseusement). */
    public String getExerciceId() {
        return exercice != null ? exercice.getId() : null;
    }
}
