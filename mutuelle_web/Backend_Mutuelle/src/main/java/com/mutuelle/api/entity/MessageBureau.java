package com.mutuelle.api.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDateTime;

/** Message de la messagerie du bureau (Bilan réunion §3.12). */
@Entity
@Table(name = "messages_bureau")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MessageBureau {

    @Id
    @Column(name = "id", length = 36, nullable = false, updatable = false)
    private String id;

    @NotNull
    @Column(name = "poste_id", length = 36, nullable = false)
    private String posteId;

    @NotNull
    @Column(name = "contenu", nullable = false, length = 2000)
    private String contenu;

    @NotNull
    @Column(name = "date_envoi", nullable = false)
    private LocalDateTime dateEnvoi;

    /** Affichage : intitulé du poste et nom de son titulaire (non enregistrés). */
    @Transient
    private String auteurPoste;

    @Transient
    private String auteurNom;
}
