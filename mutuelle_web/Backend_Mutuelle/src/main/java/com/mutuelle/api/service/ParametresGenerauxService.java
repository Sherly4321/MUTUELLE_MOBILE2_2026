package com.mutuelle.api.service;

import com.mutuelle.api.entity.ParametresGeneraux;
import com.mutuelle.api.repository.ParametresGenerauxRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Service
public class ParametresGenerauxService {

    @Autowired
    private ParametresGenerauxRepository repository;

    public ParametresGeneraux getParametres() {
        return repository.findBySingletonGuard((byte) 1)
                .orElseThrow(() -> new IllegalStateException("Les paramètres généraux n'ont pas été initialisés en base de données"));
    }

    @Autowired
    private com.mutuelle.api.repository.ExerciceRepository exerciceRepository;

    /**
     * Paramétrage (Bilan réunion §3.5) : il se fait au début de l'exercice. Pendant un exercice
     * en cours, seuls le montant d'inscription (appliqué aux nouveaux membres) et le taux
     * d'intérêt (appliqué aux emprunts suivants) peuvent changer ; le reste est figé.
     */
    @Transactional
    public ParametresGeneraux updateParametres(ParametresGeneraux updated) {
        ParametresGeneraux existing = getParametres();

        if (exerciceRepository.findByStatut("en cours").isPresent()) {
            java.util.List<String> figes = new java.util.ArrayList<>();
            if (change(updated.getMontantSolidarite(), existing.getMontantSolidarite())) figes.add("montant de solidarité");
            if (change(updated.getMontantPenaliteRetard(), existing.getMontantPenaliteRetard())) figes.add("pénalité de retard");
            if (updated.getFacteurEmprunt() != null && !updated.getFacteurEmprunt().equals(existing.getFacteurEmprunt())) figes.add("facteur d'emprunt");
            if (updated.getDureeMaximaleEmprunt() != null && !updated.getDureeMaximaleEmprunt().equals(existing.getDureeMaximaleEmprunt())) figes.add("durée maximale d'emprunt");
            if (!figes.isEmpty()) {
                throw new IllegalStateException("Paramètres figés pendant l'exercice en cours : " + String.join(", ", figes)
                        + ". Seuls le montant d'inscription et le taux d'intérêt peuvent changer ; ils s'appliquent aux nouveaux membres et aux nouveaux emprunts.");
            }
        }

        if (updated.getMontantInscription() != null) {
            existing.setMontantInscription(updated.getMontantInscription());
        }
        if (updated.getMensualiteRenflouement() != null) {
            existing.setMensualiteRenflouement(updated.getMensualiteRenflouement());
        }
        if (updated.getNbMoisRenflouement() != null) {
            existing.setNbMoisRenflouement(updated.getNbMoisRenflouement());
        }
        if (updated.getComplementRenflouement() != null) {
            existing.setComplementRenflouement(updated.getComplementRenflouement());
        }
        if (updated.getForfaitRenflouement() != null) {
            existing.setForfaitRenflouement(updated.getForfaitRenflouement());
        }
        if (updated.getMontantSolidarite() != null) {
            existing.setMontantSolidarite(updated.getMontantSolidarite());
        }
        if (updated.getTauxInteretEmprunts() != null) {
            existing.setTauxInteretEmprunts(updated.getTauxInteretEmprunts());
        }
        if (updated.getMontantPenaliteRetard() != null) {
            existing.setMontantPenaliteRetard(updated.getMontantPenaliteRetard());
        }
        if (updated.getFacteurEmprunt() != null) {
            existing.setFacteurEmprunt(updated.getFacteurEmprunt());
        }
        if (updated.getDureeMaximaleEmprunt() != null) {
            existing.setDureeMaximaleEmprunt(updated.getDureeMaximaleEmprunt());
        }

        validateParametres(existing);
        return repository.save(existing);
    }

    private void validateParametres(ParametresGeneraux parametres) {
        requirePositive(parametres.getMontantInscription(), "Le montant d'inscription");
        requirePositive(parametres.getMensualiteRenflouement(), "La mensualité de renflouement");
        requirePositive(parametres.getComplementRenflouement(), "Le complément de renflouement");
        requirePositive(parametres.getForfaitRenflouement(), "Le forfait de renflouement");
        requirePositive(parametres.getMontantSolidarite(), "Le montant de solidarité");
        requirePositive(parametres.getTauxInteretEmprunts(), "Le taux d'intérêt");
        requirePositive(parametres.getMontantPenaliteRetard(), "Le montant de pénalité");

        if (parametres.getNbMoisRenflouement() == null
                || parametres.getNbMoisRenflouement() < 1
                || parametres.getNbMoisRenflouement() > 24) {
            throw new IllegalArgumentException("Le nombre de mois de renflouement doit être compris entre 1 et 24.");
        }
        if (parametres.getFacteurEmprunt() == null || parametres.getFacteurEmprunt() < 1) {
            throw new IllegalArgumentException("Le facteur d'emprunt doit être supérieur ou égal à 1.");
        }
        if (parametres.getDureeMaximaleEmprunt() == null || parametres.getDureeMaximaleEmprunt() < 1) {
            throw new IllegalArgumentException("La durée maximale d'un emprunt doit être d'au moins 1 mois.");
        }
    }

    private static boolean change(BigDecimal nouveau, BigDecimal actuel) {
        return nouveau != null && (actuel == null || nouveau.compareTo(actuel) != 0);
    }

    private void requirePositive(BigDecimal value, String label) {
        if (value == null || value.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException(label + " doit être positif ou nul.");
        }
    }
}
