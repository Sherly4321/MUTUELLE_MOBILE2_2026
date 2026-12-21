package com.mutuelle.api.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/** Réponse mémorisée d'une écriture portant une clé d'idempotence (rejeu hors ligne). */
@Entity
@Table(name = "requetes_traitees")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RequeteTraitee {

    @Id
    @Column(name = "cle", length = 80, nullable = false, updatable = false)
    private String cle;

    @Column(name = "methode", length = 10, nullable = false)
    private String methode;

    @Column(name = "chemin", nullable = false)
    private String chemin;

    @Column(name = "statut_http", nullable = false)
    private Integer statutHttp;

    @Lob
    @Column(name = "reponse", columnDefinition = "MEDIUMTEXT")
    private String reponse;

    @Column(name = "date_traitement", nullable = false)
    private LocalDateTime dateTraitement;
}
