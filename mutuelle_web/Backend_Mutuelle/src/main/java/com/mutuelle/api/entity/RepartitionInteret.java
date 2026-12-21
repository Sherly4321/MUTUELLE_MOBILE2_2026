package com.mutuelle.api.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Trace d'une répartition mensuelle des intérêts : un mois n'est jamais réparti deux fois. */
@Entity
@Table(name = "repartitions_interets")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RepartitionInteret {

    @Id
    @Column(name = "id", length = 36, nullable = false, updatable = false)
    private String id;

    /** Mois réparti, au format AAAA-MM. */
    @Column(name = "mois", nullable = false, length = 7, unique = true)
    private String mois;

    /** Intérêts à répartir pour ce mois. */
    @Column(name = "montant", nullable = false, precision = 15, scale = 2)
    private BigDecimal montant;

    /** Somme des parties entières créditées aux épargnants. */
    @Column(name = "distribue", nullable = false, precision = 15, scale = 2)
    private BigDecimal distribue;

    /** Fractions non distribuées, conservées dans la caisse d'épargne. */
    @Column(name = "reliquat", nullable = false, precision = 15, scale = 2)
    private BigDecimal reliquat;

    @Column(name = "nb_beneficiaires", nullable = false)
    private Integer nbBeneficiaires;

    @Column(name = "date_repartition", nullable = false)
    private LocalDateTime dateRepartition;
}
