package com.mutuelle.api.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DemandePretRequest {
    @NotBlank(message = "L'identifiant du membre est obligatoire")
    private String membreId;

    @NotNull(message = "Le montant du prêt est obligatoire")
    @DecimalMin(value = "0.01", message = "Le montant du prêt doit être strictement positif")
    private BigDecimal montant;

    /** Motif de l'emprunt (facultatif quand le bureau saisit la demande). */
    @jakarta.validation.constraints.Size(max = 500, message = "Le motif ne doit pas dépasser 500 caractères")
    private String motif;

    /** Durée de remboursement souhaitée, en mois ; par défaut la durée maximale. */
    private Integer dureeMois;
}
