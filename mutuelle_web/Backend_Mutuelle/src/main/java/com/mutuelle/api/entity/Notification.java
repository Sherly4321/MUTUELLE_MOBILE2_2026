package com.mutuelle.api.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDateTime;

/** Notification adressée à un membre ou à un poste du bureau (Bilan réunion §3.12). */
@Entity
@Table(name = "notifications")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Notification {

    @Id
    @Column(name = "id", length = 36, nullable = false, updatable = false)
    private String id;

    @Column(name = "destinataire_membre_id", length = 36)
    private String destinataireMembreId;

    /** SG, PR ou TR. */
    @Column(name = "destinataire_role", length = 10)
    private String destinataireRole;

    @NotNull
    @Column(name = "titre", nullable = false)
    private String titre;

    @NotNull
    @Column(name = "message", nullable = false, length = 1000)
    private String message;

    /** Fonction de l'application à ouvrir (ex. « adhesions »), facultatif. */
    @Column(name = "lien", length = 100)
    private String lien;

    @NotNull
    @Column(name = "lu", nullable = false)
    private Boolean lu;

    @NotNull
    @Column(name = "date_creation", nullable = false)
    private LocalDateTime dateCreation;
}
