package com.mutuelle.api.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.*;

/**
 * Session de la mutuelle : réunion mensuelle d'un exercice (lot 11).
 * Générées à l'ouverture de l'exercice, modifiables par la secrétaire générale.
 * L'exercice est référencé par son identifiant (clé étrangère côté base, ON DELETE CASCADE).
 */
@Entity
@Table(name = "sessions")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SessionReunion {

    @Id
    @Column(name = "id", length = 36, nullable = false, updatable = false)
    private String id;

    @Column(name = "exercice_id", length = 36, nullable = false, updatable = false)
    private String exerciceId;

    @Column(name = "numero", nullable = false)
    private Integer numero;

    @Column(name = "date_session", nullable = false)
    private LocalDateTime dateSession;

    @Column(name = "lieu", length = 150)
    private String lieu;

    @Enumerated(EnumType.STRING)
    @Column(name = "statut", nullable = false, length = 10)
    @Builder.Default
    private StatutSession statut = StatutSession.PREVUE;

    @Column(name = "notes", length = 1000)
    private String notes;
}
