package com.mutuelle.api.service;

import com.mutuelle.api.entity.*;
import com.mutuelle.api.repository.DepenseRepository;
import com.mutuelle.api.repository.ParametresGenerauxRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Dépenses de fonctionnement (Bilan réunion §3.1) : agapé, prime annuelle du bureau
 * et autres sorties de fonctionnement. Elles sont imputées à la caisse d'inscription
 * et entrent dans le calcul du renflouement de fin d'exercice.
 */
@Service
@Slf4j
public class DepenseService {

    @Autowired private DepenseRepository depenseRepository;
    @Autowired private ExerciceService exerciceService;
    @Autowired private ParametresGenerauxService parametresGenerauxService;
    @Autowired private ParametresGenerauxRepository parametresGenerauxRepository;
    @Autowired private JournalOperationService journal;
    @Autowired private SimulationClock horloge;

    @Transactional
    public Depense enregistrer(NatureDepense nature, BigDecimal montant, String libelle) {
        Exercice exercice = exerciceService.requireExerciceEnCours();
        if (nature == null) {
            throw new IllegalArgumentException("La nature de la dépense est obligatoire (AGAPE, PRIME_BUREAU ou AUTRE_FONCTIONNEMENT).");
        }
        if (montant == null || montant.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Le montant de la dépense doit être supérieur à 0 FCFA.");
        }

        ParametresGeneraux parametres = parametresGenerauxService.getParametres();
        BigDecimal caisse = parametres.getCaisseInscriptions() != null ? parametres.getCaisseInscriptions() : BigDecimal.ZERO;
        if (caisse.compareTo(montant) < 0) {
            throw new IllegalStateException("Fonds insuffisants dans la caisse d'inscription (disponible : "
                    + caisse.stripTrailingZeros().toPlainString() + " FCFA).");
        }
        parametres.setCaisseInscriptions(caisse.subtract(montant));
        parametresGenerauxRepository.save(parametres);

        Depense depense = depenseRepository.save(Depense.builder()
                .id(UUID.randomUUID().toString())
                .exercice(exercice)
                .nature(nature)
                .montant(montant)
                .libelle(libelle)
                .dateDepense(horloge.now())
                .build());

        TypeOperation type = nature == NatureDepense.AGAPE ? TypeOperation.AGAPE : TypeOperation.DEPENSE_FONCTIONNEMENT;
        journal.enregistrer(type, montant, null, exercice, "depense", depense.getId(),
                libelle != null && !libelle.isBlank() ? libelle : libelleParDefaut(nature));

        log.info("[DEPENSE] {} de {} FCFA prélevée sur la caisse d'inscription.", nature, montant);
        return depense;
    }

    @Transactional(readOnly = true)
    public List<Depense> lister(String exerciceId) {
        return exerciceId != null
                ? depenseRepository.findByExerciceIdOrderByDateDepenseDesc(exerciceId)
                : depenseRepository.findAllByOrderByDateDepenseDesc();
    }

    private static String libelleParDefaut(NatureDepense nature) {
        return switch (nature) {
            case AGAPE -> "Agapé";
            case PRIME_BUREAU -> "Prime du bureau";
            case AUTRE_FONCTIONNEMENT -> "Dépense de fonctionnement";
        };
    }
}
