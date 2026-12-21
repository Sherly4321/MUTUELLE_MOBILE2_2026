package com.mutuelle.api.service;

import com.mutuelle.api.entity.Membre;
import com.mutuelle.api.entity.ParametresGeneraux;
import com.mutuelle.api.entity.RepartitionInteret;
import com.mutuelle.api.repository.MembreRepository;
import com.mutuelle.api.repository.ParametresGenerauxRepository;
import com.mutuelle.api.repository.RepartitionInteretRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Répartition mensuelle des intérêts de l'épargne (Bilan réunion §3.7).
 *
 * <p>Les intérêts retenus sur les emprunts du mois sont répartis entre les membres qui épargnent,
 * au prorata de leur épargne. L'intérêt crédité est ajouté à l'épargne : il entre dans la base du
 * mois suivant (intérêts composés, T → T + X). Seule la partie entière est créditée ; les fractions
 * restent dans la caisse d'épargne, au bénéfice de la mutuelle (jamais vers la caisse d'inscription).</p>
 */
@Service
@Slf4j
public class InteretService {

    @Autowired private MembreRepository membreRepository;
    @Autowired private ParametresGenerauxService parametresGenerauxService;
    @Autowired private ParametresGenerauxRepository parametresGenerauxRepository;
    @Autowired private RepartitionInteretRepository repartitionRepository;
    @Autowired private SimulationClock horloge;

    /** Ajoute un intérêt retenu à la réserve en attente de répartition. */
    @Transactional
    public void ajouterAReserve(BigDecimal interet) {
        if (interet == null || interet.signum() <= 0) return;
        ParametresGeneraux p = parametresGenerauxService.getParametres();
        p.setInteretsARepartir(valeur(p.getInteretsARepartir()).add(interet));
        parametresGenerauxRepository.save(p);
    }

    /**
     * Répartit la réserve pour le mois écoulé (le mois précédant la date courante), si ce
     * n'est pas déjà fait.
     *
     * @return la répartition effectuée, ou vide si le mois a déjà été traité
     */
    @Transactional
    public Optional<RepartitionInteret> repartirMoisEcoule() {
        return repartir(YearMonth.from(horloge.now()).minusMonths(1));
    }

    @Transactional
    public Optional<RepartitionInteret> repartir(YearMonth mois) {
        String cle = mois.toString();
        if (repartitionRepository.existsByMois(cle)) {
            return Optional.empty();
        }
        ParametresGeneraux p = parametresGenerauxService.getParametres();
        BigDecimal montant = valeur(p.getInteretsARepartir());

        List<Membre> epargnants = membreRepository.findAll().stream()
                .filter(m -> m.getEpargne() != null && m.getEpargne().signum() > 0)
                .toList();
        BigDecimal totalEpargne = epargnants.stream().map(Membre::getEpargne).reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal distribue = BigDecimal.ZERO;
        int nb = 0;
        if (montant.signum() > 0 && totalEpargne.signum() > 0) {
            for (Membre m : epargnants) {
                BigDecimal part = montant.multiply(m.getEpargne()).divide(totalEpargne, 0, RoundingMode.DOWN);
                if (part.signum() > 0) {
                    m.setEpargne(m.getEpargne().add(part));
                    m.setInteret(valeur(m.getInteret()).add(part));
                    membreRepository.save(m);
                    distribue = distribue.add(part);
                    nb++;
                }
            }
        }
        BigDecimal reliquat = montant.subtract(distribue);
        if (distribue.add(reliquat).compareTo(montant) != 0) {
            throw new IllegalStateException("Répartition des intérêts incohérente pour " + cle);
        }

        // La réserve est vidée : le distribué est désormais dans l'épargne des membres,
        // le reliquat reste dans la caisse d'épargne sans être attribué.
        p.setInteretsARepartir(BigDecimal.ZERO);
        parametresGenerauxRepository.save(p);

        RepartitionInteret r = repartitionRepository.save(RepartitionInteret.builder()
                .id(UUID.randomUUID().toString())
                .mois(cle)
                .montant(montant)
                .distribue(distribue)
                .reliquat(reliquat)
                .nbBeneficiaires(nb)
                .dateRepartition(horloge.now())
                .build());
        log.info("[INTERETS] Mois {} : {} à répartir, {} distribués à {} épargnants, reliquat {} conservé en caisse d'épargne.",
                cle, montant, distribue, nb, reliquat);
        return Optional.of(r);
    }

    @Transactional(readOnly = true)
    public List<RepartitionInteret> historique() {
        return repartitionRepository.findAllByOrderByMoisDesc();
    }

    private static BigDecimal valeur(BigDecimal v) {
        return v != null ? v : BigDecimal.ZERO;
    }
}
