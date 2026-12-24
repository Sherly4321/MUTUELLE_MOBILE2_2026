package com.mutuelle.api.service;

import com.mutuelle.api.entity.*;
import com.mutuelle.api.repository.MembreRepository;
import com.mutuelle.api.repository.OperationRepository;
import com.mutuelle.api.repository.ParametresGenerauxRepository;
import com.mutuelle.api.repository.RenflouementRepository;
import lombok.Builder;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.UUID;

/**
 * Renflouement annuel ventilé (Bilan réunion §3.1, §3.2).
 *
 * <ul>
 *   <li>Dépenses d'assistance de l'exercice (écritures AIDE) → part destinée à la caisse de solidarité.</li>
 *   <li>Agapé + prime du bureau + autres dépenses de fonctionnement → part destinée à la caisse d'inscription.</li>
 *   <li>Chaque total est divisé par le nombre de membres actifs (comptes non désactivés). Tous contribuent,
 *       y compris les bénéficiaires d'aides et les membres qui ont déjà une dette.</li>
 *   <li>Aucune pénalité de retard sur le renflouement.</li>
 * </ul>
 */
@Service
@Slf4j
public class RenflouementService {

    @Autowired private RenflouementRepository renflouementRepository;
    @Autowired private MembreRepository membreRepository;
    @Autowired private OperationRepository operationRepository;
    @Autowired private ParametresGenerauxService parametresGenerauxService;
    @Autowired private ParametresGenerauxRepository parametresGenerauxRepository;
    @Autowired private JournalOperationService journal;
    @Autowired private SimulationClock horloge;

    /** Résultat (ou aperçu) du calcul pour un exercice. */
    @Data
    @Builder
    public static class Calcul {
        private String exerciceId;
        private BigDecimal totalAssistances;
        private BigDecimal totalFonctionnement;
        /** Nombre de contributeurs (membres actifs) ; nom conservé pour les applications déjà installées. */
        private long nbMembresAJour;
        private BigDecimal partSolidarite;
        private BigDecimal partInscription;
        private BigDecimal partTotale;
        private boolean dejaCalcule;
    }

    /** Aperçu du calcul, sans rien enregistrer. */
    @Transactional(readOnly = true)
    public Calcul simuler(Exercice exercice) {
        List<Membre> contributeurs = membresActifs();
        return construire(exercice, contributeurs.size());
    }

    /**
     * Calcule et enregistre les parts de renflouement de l'exercice (appelé à la clôture).
     * Idempotent : un exercice déjà calculé n'est pas recalculé.
     */
    @Transactional
    public Calcul calculer(Exercice exercice) {
        if (renflouementRepository.existsByExercice_Id(exercice.getId())) {
            Calcul c = simuler(exercice);
            c.setDejaCalcule(true);
            return c;
        }
        List<Membre> contributeurs = membresActifs();
        Calcul calcul = construire(exercice, contributeurs.size());
        if (contributeurs.isEmpty() || calcul.getPartTotale().signum() == 0) {
            log.info("[RENFLOUEMENT] Exercice {} : rien à renflouer (membres actifs : {}, total : {}).",
                    exercice.getId(), contributeurs.size(), calcul.getPartTotale());
            return calcul;
        }
        for (Membre membre : contributeurs) {
            renflouementRepository.save(Renflouement.builder()
                    .id(UUID.randomUUID().toString())
                    .membre(membre)
                    .exercice(exercice)
                    .partSolidarite(calcul.getPartSolidarite())
                    .partInscription(calcul.getPartInscription())
                    .dateCalcul(horloge.now())
                    .build());
            membre.setDetteRenflouement(valeur(membre.getDetteRenflouement()).add(calcul.getPartTotale()));
            membre.mettreAJourEtat();
            membreRepository.save(membre);
        }
        log.info("[RENFLOUEMENT] Exercice {} : assistances {} + fonctionnement {} répartis entre {} membres actifs "
                        + "→ part solidarité {}, part inscription {}.",
                exercice.getId(), calcul.getTotalAssistances(), calcul.getTotalFonctionnement(),
                contributeurs.size(), calcul.getPartSolidarite(), calcul.getPartInscription());
        return calcul;
    }

    @Transactional(readOnly = true)
    public List<Renflouement> lister(String exerciceId, String membreId) {
        if (membreId != null) {
            return renflouementRepository.findByMembreIdOrderByDateCalculAsc(membreId);
        }
        if (exerciceId != null) {
            return renflouementRepository.findByExercice_Id(exerciceId);
        }
        return renflouementRepository.findAllByOrderByDateCalculDesc();
    }

    /**
     * Applique un paiement de renflouement validé : il solde d'abord les renflouements les plus
     * anciens, et dans chacun la part solidarité avant la part inscription. Chaque part réalimente
     * sa caisse et fait l'objet d'une écriture distincte au journal.
     *
     * @return montant effectivement imputé
     */
    @Transactional
    public BigDecimal appliquerPaiement(Membre membre, BigDecimal montant, Exercice exercice,
                                        String referenceType, String referenceId) {
        BigDecimal reste = montant;
        BigDecimal versSolidarite = BigDecimal.ZERO;
        BigDecimal versInscription = BigDecimal.ZERO;
        for (Renflouement r : renflouementRepository.findByMembreIdOrderByDateCalculAsc(membre.getId())) {
            if (reste.signum() <= 0) break;
            BigDecimal s = reste.min(r.getResteSolidarite());
            if (s.signum() > 0) {
                r.setPayeSolidarite(r.getPayeSolidarite().add(s));
                versSolidarite = versSolidarite.add(s);
                reste = reste.subtract(s);
            }
            BigDecimal i = reste.min(r.getResteInscription());
            if (i.signum() > 0) {
                r.setPayeInscription(r.getPayeInscription().add(i));
                versInscription = versInscription.add(i);
                reste = reste.subtract(i);
            }
            renflouementRepository.save(r);
        }
        BigDecimal impute = versSolidarite.add(versInscription);
        if (impute.signum() == 0) {
            return impute;
        }

        ParametresGeneraux parametres = parametresGenerauxService.getParametres();
        parametres.setCaisseSolidarites(valeur(parametres.getCaisseSolidarites()).add(versSolidarite));
        parametres.setCaisseInscriptions(valeur(parametres.getCaisseInscriptions()).add(versInscription));
        parametresGenerauxRepository.save(parametres);

        membre.setDetteRenflouement(valeur(membre.getDetteRenflouement()).subtract(impute).max(BigDecimal.ZERO));
        membre.mettreAJourEtat();
        membreRepository.save(membre);

        if (versSolidarite.signum() > 0) {
            journal.enregistrerDansCaisse(TypeOperation.RENFLOUEMENT, CaisseOperation.SOLIDARITE, versSolidarite,
                    membre, exercice, null, referenceType + "-sol", referenceId, null,
                    "Renflouement — part assistances (caisse solidarité)");
        }
        if (versInscription.signum() > 0) {
            journal.enregistrerDansCaisse(TypeOperation.RENFLOUEMENT, CaisseOperation.INSCRIPTION, versInscription,
                    membre, exercice, null, referenceType + "-ins", referenceId, null,
                    "Renflouement — part fonctionnement (caisse inscription)");
        }
        log.info("[RENFLOUEMENT] Paiement de {} pour {} : {} en solidarité, {} en inscription.",
                impute, membre.getCouriel(), versSolidarite, versInscription);
        return impute;
    }

    /** Contributeurs au renflouement : tous les membres dont le compte n'est pas désactivé. */
    private List<Membre> membresActifs() {
        return membreRepository.findAll().stream()
                .filter(m -> !Boolean.FALSE.equals(m.getActif()))
                .toList();
    }

    private Calcul construire(Exercice exercice, long nbContributeurs) {
        BigDecimal assistances = valeur(operationRepository.totalParTypeEtExercice(TypeOperation.AIDE, exercice.getId()));
        BigDecimal fonctionnement = valeur(operationRepository.totalParTypeEtExercice(TypeOperation.AGAPE, exercice.getId()))
                .add(valeur(operationRepository.totalParTypeEtExercice(TypeOperation.DEPENSE_FONCTIONNEMENT, exercice.getId())));
        BigDecimal partS = BigDecimal.ZERO;
        BigDecimal partI = BigDecimal.ZERO;
        if (nbContributeurs > 0) {
            BigDecimal n = BigDecimal.valueOf(nbContributeurs);
            partS = assistances.divide(n, 0, RoundingMode.CEILING);
            partI = fonctionnement.divide(n, 0, RoundingMode.CEILING);
        }
        return Calcul.builder()
                .exerciceId(exercice.getId())
                .totalAssistances(assistances)
                .totalFonctionnement(fonctionnement)
                .nbMembresAJour(nbContributeurs)
                .partSolidarite(partS)
                .partInscription(partI)
                .partTotale(partS.add(partI))
                .dejaCalcule(false)
                .build();
    }

    private static BigDecimal valeur(BigDecimal v) {
        return v != null ? v : BigDecimal.ZERO;
    }
}
