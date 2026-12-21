package com.mutuelle.api.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.*;

/** Formulaire public de demande d'adhésion. */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DemandeAdhesionRequest {

    @NotBlank(message = "Le nom est obligatoire")
    @Size(max = 255)
    private String nom;

    @Size(max = 255)
    private String prenom;

    @NotBlank(message = "L'adresse courriel est obligatoire")
    @Email(message = "L'adresse courriel doit respecter le format valide")
    @Pattern(regexp = "^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$", message = "L'adresse courriel doit respecter le format valide")
    private String couriel;

    @NotBlank(message = "Le téléphone est obligatoire")
    @Pattern(
            regexp = "^(?:\\+?237)?[26]\\d{8}$",
            message = "Le téléphone doit être un numéro camerounais valide (mobile 6XXXXXXXX ou Camtel 2XXXXXXXX)"
    )
    private String telephone;

    /** Courriel ou téléphone du membre parrain (facultatif). */
    @Size(max = 255)
    private String parrain;

    @Size(max = 500)
    private String message;
}
