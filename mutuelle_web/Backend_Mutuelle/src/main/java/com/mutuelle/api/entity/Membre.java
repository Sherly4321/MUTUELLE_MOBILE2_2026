package com.mutuelle.api.entity;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;
import java.math.BigDecimal;

@Entity
@Table(name = "membres")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Membre {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false, length = 36)
    private String id;

    @NotBlank(message = "Le nom est obligatoire")
    @Column(name = "nom", nullable = false)
    private String nom;

    @Column(name = "prenom")
    private String prenom;

    @NotBlank(message = "L'adresse courriel est obligatoire")
    @Email(message = "L'adresse courriel doit respecter le format valide")
    @Pattern(regexp = "^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$", message = "L'adresse courriel doit respecter le format valide")
    @Column(name = "couriel", nullable = false, unique = true)
    private String couriel;

    @NotBlank(message = "Le téléphone est obligatoire")
    @Pattern(
            regexp = "^(?:\\+?237)?[26]\\d{8}$",
            message = "Le téléphone doit être un numéro camerounais valide (mobile 6XXXXXXXX ou Camtel 2XXXXXXXX)"
    )
    @Column(name = "telephone", nullable = false, length = 50)
    private String telephone;

    @Pattern(regexp = "^.*\\.(jpe?g|png)$", message = "La photo doit être au format JPEG, JPG ou PNG")
    @Column(name = "photo", length = 512)
    private String photo;

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @Column(name = "mot_de_passe", nullable = false)
    private String motDePasse;

    @Column(name = "compte_verifie", nullable = false)
    @Builder.Default
    private Boolean compteVerifie = false;

    @Column(name = "inscription_payee", nullable = false)
    @Builder.Default
    private Boolean inscriptionPayee = false;

    @Column(name = "solidarite_payee", nullable = false)
    @Builder.Default
    private Boolean solidaritePayee = false;

    @Column(name = "dette_solidarite", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal detteSolidarite = BigDecimal.ZERO;

    @Column(name = "dette_inscription", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal detteInscription = BigDecimal.ZERO;

    /** Reste dû de renflouement (somme des restes de la table renflouements). */
    @Column(name = "dette_renflouement", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal detteRenflouement = BigDecimal.ZERO;

    /** Montant d'inscription en vigueur au moment de l'adhésion (non rétroactif). */
    @Column(name = "montant_inscription_applique", precision = 15, scale = 2)
    private BigDecimal montantInscriptionApplique;

    @Column(name = "epargne", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal epargne = BigDecimal.ZERO;

    @Column(name = "interet", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal interet = BigDecimal.ZERO;

    @Column(name = "dette", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal dette = BigDecimal.ZERO;

    @Column(name = "etat", nullable = false, length = 50)
    @Builder.Default
    private String etat = "a jour";

    @Column(name = "actif", nullable = false)
    @Builder.Default
    private Boolean actif = true;

    @Column(name = "couriel_en_attente", unique = true)
    private String courielEnAttente;

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @Column(name = "code_confirmation_couriel")
    private String codeConfirmationCouriel;

    @Column(name = "expiration_confirmation_couriel")
    private LocalDateTime expirationConfirmationCouriel;

    @CreationTimestamp
    @Column(name = "date_creation", nullable = false, updatable = false)
    private LocalDateTime dateCreation;

    @UpdateTimestamp
    @Column(name = "date_derniere_connexion", nullable = false)
    private LocalDateTime dateDerniereConnexion;

    /** Seuil d'inactivité (« inscription caduque ») : dette strictement supérieure à ce montant. */
    public static final BigDecimal SEUIL_INACTIVITE = new BigDecimal("200000.00");

    /**
     * État calculé à partir des dettes de solidarité et de renflouement (l'emprunt n'en fait pas partie) :
     * aucune dette → « a jour » ; dette &gt; 200 000 → « Inactif » ; sinon « non a jour ».
     */
    @PrePersist
    @PreUpdate
    public void mettreAJourEtat() {
        if (Boolean.FALSE.equals(this.actif)) {
            this.etat = "Inactif";
            return;
        }
        BigDecimal dette = getDetteSolidariteEtRenflouement();
        if (dette.compareTo(SEUIL_INACTIVITE) > 0) {
            this.etat = "Inactif";
        } else if (dette.compareTo(BigDecimal.ZERO) > 0) {
            this.etat = "non a jour";
        } else {
            this.etat = "a jour";
        }
    }

    /** Dette de solidarité + dette de renflouement (critère « à jour » de la réunion). */
    @com.fasterxml.jackson.annotation.JsonIgnore
    public BigDecimal getDetteSolidariteEtRenflouement() {
        BigDecimal s = this.detteSolidarite != null ? this.detteSolidarite : BigDecimal.ZERO;
        BigDecimal r = this.detteRenflouement != null ? this.detteRenflouement : BigDecimal.ZERO;
        return s.add(r);
    }

    /** Message affiché à un membre en « inscription caduque ». */
    public String getMessageEtat() {
        return "Inactif".equals(this.etat)
                ? "Votre inscription est caduque. Contactez l'administrateur pour régler vos dettes."
                : null;
    }

    /** Membre qui a parrainé ce membre (facultatif, Bilan réunion §3.11). */
    @Column(name = "parrain_id", length = 36)
    private String parrainId;

    /**
     * Mot de passe en clair généré à la création, renvoyé une seule fois au SG
     * dans la réponse de création. Jamais enregistré en base.
     */
    @jakarta.persistence.Transient
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    private String motDePasseInitial;

    /** Connexion interdite : compte désactivé ou inscription caduque (dette > seuil). */
    @com.fasterxml.jackson.annotation.JsonIgnore
    public boolean isConnexionBloquee() {
        mettreAJourEtat();
        return Boolean.FALSE.equals(this.actif) || "Inactif".equals(this.etat);
    }
}
