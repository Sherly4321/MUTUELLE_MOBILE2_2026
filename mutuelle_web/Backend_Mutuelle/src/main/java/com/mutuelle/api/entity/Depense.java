package com.mutuelle.api.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Dépense de fonctionnement (agapé, prime du bureau, autre), sur la caisse d'inscription. */
@Entity
@Table(name = "depenses")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Depense {

    @Id
    @Column(name = "id", length = 36, nullable = false, updatable = false)
    private String id;

    @NotNull
    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "exercice_id", nullable = false)
    private Exercice exercice;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "nature", nullable = false, length = 30)
    private NatureDepense nature;

    @NotNull
    @Column(name = "montant", nullable = false, precision = 15, scale = 2)
    private BigDecimal montant;

    @Column(name = "libelle")
    private String libelle;

    @NotNull
    @Column(name = "date_depense", nullable = false)
    private LocalDateTime dateDepense;
}
