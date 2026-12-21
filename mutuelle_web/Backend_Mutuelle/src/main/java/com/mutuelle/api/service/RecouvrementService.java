package com.mutuelle.api.service;

import com.mutuelle.api.entity.*;
import com.mutuelle.api.repository.MembreRepository;
import com.mutuelle.api.repository.ParametresGenerauxRepository;
import lombok.Builder;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Recouvrement des dettes sur l'épargne (Bilan réunion §3.9).
 * Un membre qui n'est pas à jour et qui possède une épargne voit un montant prélevé sur celle-ci
 * pour solder sa dette de solidarité puis sa dette de renflouement. Le prélèvement sur un prêt
 * n'est pas défini par la réunion et n'est donc pas réalisé.
 */
@Service
@Slf4j
public class RecouvrementService {

    @Autowired private MembreRepository membreRepository;
    @Autowired private ExerciceService exerciceService;
    @Autowired private ParametresGenerauxService parametresGenerauxService;
    @Autowired private ParametresGenerauxRepository parametresGenerauxRepository;
    @Autowired private RenflouementService renflouementService;
    @Autowired private JournalOperationService journal;

    @Data
    @Builder
    public static class Resultat {
        private BigDecimal preleveSolidarite;
        private BigDecimal preleveRenflouement;
        private BigDecimal epargneRestante;
        private BigDecimal detteRestante;
        private String message;
    }

    @Transactional
    public Resultat recouvrerSurEpargne(String membreId) {
        Exercice exercice = exerciceService.requireExerciceEnCours();
        Membre membre = membreRepository.findById(membreId)
                .orElseThrow(() -> new IllegalArgumentException("Membre avec l'id " + membreId + " n'existe pas"));

        BigDecimal epargne = valeur(membre.getEpargne());
        BigDecimal detteSol = valeur(membre.getDetteSolidarite());
        BigDecimal detteRenfl = valeur(membre.getDetteRenflouement());
        if (detteSol.add(detteRenfl).signum() == 0) {
            throw new IllegalStateException("Ce membre est à jour : rien à recouvrer.");
        }
        if (epargne.signum() == 0) {
            throw new IllegalStateException("Ce membre n'a pas d'épargne sur laquelle prélever.");
        }

        String reference = UUID.randomUUID().toString();
        BigDecimal sol = epargne.min(detteSol);
        BigDecimal renfl = epargne.subtract(sol).min(detteRenfl);
        BigDecimal total = sol.add(renfl);

        // Sortie de la caisse d'épargne.
        ParametresGeneraux p = parametresGenerauxService.getParametres();
        p.setCaisseEpargnes(valeur(p.getCaisseEpargnes()).subtract(total));
        if (sol.signum() > 0) {
            p.setCaisseSolidarites(valeur(p.getCaisseSolidarites()).add(sol));
        }
        parametresGenerauxRepository.save(p);

        membre.setEpargne(epargne.subtract(total));
        Operation parent = journal.enregistrer(TypeOperation.RETRAIT, total, membre, exercice, null,
                "recouvrement", reference, null, "Prélèvement sur l'épargne pour recouvrement de dettes");

        if (sol.signum() > 0) {
            membre.setDetteSolidarite(detteSol.subtract(sol));
            if (membre.getDetteSolidarite().signum() == 0) {
                membre.setSolidaritePayee(true);
            }
            journal.enregistrer(TypeOperation.SOLIDARITE, sol, membre, exercice, null,
                    "recouvrement", reference, parent != null ? parent.getId() : null,
                    "Solidarité recouvrée sur l'épargne");
        }
        membre.mettreAJourEtat();
        membreRepository.save(membre);

        if (renfl.signum() > 0) {
            renflouementService.appliquerPaiement(membre, renfl, exercice, "recouvrement", reference);
        }

        Membre apres = membreRepository.findById(membreId).orElseThrow();
        log.info("[RECOUVREMENT] {} : {} prélevés sur l'épargne (solidarité {}, renflouement {}).",
                membre.getCouriel(), total, sol, renfl);
        return Resultat.builder()
                .preleveSolidarite(sol)
                .preleveRenflouement(renfl)
                .epargneRestante(apres.getEpargne())
                .detteRestante(apres.getDetteSolidariteEtRenflouement())
                .message(apres.getDetteSolidariteEtRenflouement().signum() > 0
                        ? "Épargne insuffisante : une dette reste à régler."
                        : "Dettes soldées sur l'épargne.")
                .build();
    }

    private static BigDecimal valeur(BigDecimal v) {
        return v != null ? v : BigDecimal.ZERO;
    }
}
