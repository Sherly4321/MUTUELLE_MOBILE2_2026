package com.mutuelle.api.service;

import com.mutuelle.api.dto.DettesResponse;
import com.mutuelle.api.entity.Membre;
import com.mutuelle.api.entity.Pret;
import com.mutuelle.api.entity.TypeOperation;
import com.mutuelle.api.repository.MembreRepository;
import com.mutuelle.api.repository.OperationRepository;
import com.mutuelle.api.repository.PretRepository;
import com.mutuelle.api.repository.RemboursementRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/**
 * Vue consolidée des dettes d'un membre — besoin BF-21, lot L16.
 *
 * <p>« Les trois dettes exposées par une même ressource, sans confusion entre
 * elles » (Cadrage DG-02 §7). Chaque valeur est lue à sa source et jamais
 * recomposée à partir d'un agrégat non pertinent :</p>
 * <ul>
 *   <li><strong>solidarité</strong> : {@code membres.dette_solidarite} ;</li>
 *   <li><strong>inscription</strong> : {@code membres.dette_inscription} ;</li>
 *   <li><strong>emprunt</strong> : somme, prêt par prêt, du montant à
 *       rembourser diminué des remboursements <em>validés</em> de ce prêt —
 *       jamais la dette agrégée du membre (Contrat API API-02 §6.5) ;</li>
 *   <li><strong>renflouement</strong> : reste dû des parts de renflouement.</li>
 * </ul>
 *
 * <p>Le renflouement est calculé à la clôture de chaque exercice (V33, table
 * {@code renflouements}) ; son reste dû est exposé séparément.</p>
 */
@Service
public class DettesMembreService {

    /** Statut d'un remboursement validé dans la base réelle. */
    private static final String REMBOURSEMENT_VALIDE = "valide_tr";

    /** Statut d'un prêt non soldé dans la base réelle. */
    private static final String PRET_NON_SOLDE = "non rembourse";

    @Autowired
    private MembreRepository membreRepository;

    @Autowired
    private PretRepository pretRepository;

    @Autowired
    private RemboursementRepository remboursementRepository;

    @Autowired
    private OperationRepository operationRepository;

    /**
     * @throws IllegalArgumentException si le membre est inconnu (404 côté API)
     */
    @Transactional(readOnly = true)
    public DettesResponse dettesDuMembre(String membreId) {
        Membre membre = membreRepository.findById(membreId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Aucun membre ne porte l'identifiant " + membreId + "."));

        BigDecimal detteSolidarite = valeur(membre.getDetteSolidarite());
        BigDecimal detteInscription = valeur(membre.getDetteInscription());
        BigDecimal detteEmprunt = resteDuEmprunts(membreId);
        BigDecimal detteRenflouement = resteDuRenflouement(membreId);

        BigDecimal total = detteSolidarite
                .add(detteInscription)
                .add(detteEmprunt)
                .add(detteRenflouement);

        return DettesResponse.builder()
                .membreId(membreId)
                .detteSolidarite(detteSolidarite)
                .detteInscription(detteInscription)
                .detteEmprunt(detteEmprunt)
                .detteRenflouement(detteRenflouement)
                .total(total)
                .build();
    }

    /**
     * Reste dû d'emprunt, calculé prêt par prêt à partir des remboursements
     * validés de chaque prêt. Aucun solde négatif n'est produit.
     */
    @Transactional(readOnly = true)
    public BigDecimal resteDuEmprunts(String membreId) {
        List<Pret> prets = pretRepository.findByMembreIdAndStatut(membreId, PRET_NON_SOLDE);
        BigDecimal total = BigDecimal.ZERO;
        for (Pret pret : prets) {
            BigDecimal rembourse = valeur(
                    remboursementRepository.sumMontantByPretIdAndStatut(pret.getId(), REMBOURSEMENT_VALIDE));
            BigDecimal reste = valeur(pret.getMontantARembourser()).subtract(rembourse);
            if (reste.compareTo(BigDecimal.ZERO) > 0) {
                total = total.add(reste);
            }
        }
        return total;
    }

    /**
     * Dette de renflouement : reste dû des parts calculées à la clôture des exercices
     * (table renflouements, résumée dans membres.dette_renflouement).
     */
    private BigDecimal resteDuRenflouement(String membreId) {
        return membreRepository.findById(membreId)
                .map(m -> valeur(m.getDetteRenflouement()))
                .orElse(BigDecimal.ZERO);
    }

    private static BigDecimal valeur(BigDecimal montant) {
        return montant != null ? montant : BigDecimal.ZERO;
    }
}
