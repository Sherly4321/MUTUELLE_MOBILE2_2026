package com.mutuelle.api.service;

import com.mutuelle.api.dto.ExerciceCreationResponse;
import com.mutuelle.api.entity.Exercice;
import com.mutuelle.api.entity.ParametresGeneraux;
import com.mutuelle.api.repository.ExerciceRepository;
import com.mutuelle.api.repository.MembreRepository;
import com.mutuelle.api.repository.PretRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@Transactional
@Slf4j
public class ExerciceService {

    public static final String MESSAGE_AUCUN_EXERCICE =
            "Aucun exercice en cours. Opération impossible.";

    @Autowired
    private ExerciceRepository exerciceRepository;

    @Autowired
    private MembreRepository membreRepository;

    @Autowired
    private PretRepository pretRepository;

    @Autowired
    private ParametresGenerauxService parametresGenerauxService;

    @Autowired
    private SimulationClock horloge;

    @Autowired
    @org.springframework.context.annotation.Lazy
    private RenflouementService renflouementService;

    public Optional<Exercice> getExerciceEnCours() {
        return exerciceRepository.findByStatut("en cours");
    }

    public Exercice requireExerciceEnCours() {
        return getExerciceEnCours()
                .orElseThrow(() -> new IllegalStateException(MESSAGE_AUCUN_EXERCICE));
    }

    public List<Exercice> listerExercices() {
        return exerciceRepository.findAllByOrderByDateOuvertureDesc();
    }

    /** Ouverture sans date de fin (compatibilité) : aucune contrainte de clôture. */
    public ExerciceCreationResponse ouvrirExercice(boolean force) {
        return ouvrirExercice(force, null, null);
    }

    /**
     * Ouvre un exercice. Les paramètres sont fixés au début de l'exercice ; la date de fin
     * prévue empêche une clôture anticipée (Bilan réunion §3.5, §3.14).
     *
     * <p>Le renflouement n'est plus calculé ici : il est calculé à la clôture, à partir des
     * dépenses réelles de l'exercice (voir {@link RenflouementService}).</p>
     *
     * @param dateDebut date de début, ou {@code null} pour maintenant
     * @param dateFin   date de fin prévue, ou {@code null} pour ne pas en fixer
     */
    public ExerciceCreationResponse ouvrirExercice(boolean force, LocalDateTime dateDebut, LocalDateTime dateFin) {
        if (exerciceRepository.findByStatut("en cours").isPresent()) {
            throw new IllegalStateException("Il y a déjà un exercice en cours.");
        }

        if (!force && pretRepository.existsByStatut("non rembourse")) {
            throw new IllegalStateException("Impossible d'ouvrir un exercice car il y a des emprunts non remboursés.");
        }

        if (membreRepository.count() == 0) {
            throw new IllegalStateException("Aucun membre enregistré dans la mutuelle.");
        }

        LocalDateTime debut = dateDebut != null ? dateDebut : horloge.now();
        if (dateFin != null && !dateFin.isAfter(debut)) {
            throw new IllegalArgumentException("La date de fin de l'exercice doit être postérieure à sa date de début.");
        }

        Exercice exercice = Exercice.builder()
                .id(UUID.randomUUID().toString())
                .dateOuverture(debut)
                .dateFinPrevue(dateFin)
                .statut("en cours")
                .build();
        Exercice saved = exerciceRepository.save(exercice);

        long membresActifs = membreRepository.countByEtatNot("Inactif");
        log.info("[EXERCICE] Nouvel exercice ouvert (ID: {}), du {} au {}.", saved.getId(), debut, dateFin);

        return ExerciceCreationResponse.builder()
                .exercice(saved)
                .partSolidarite(BigDecimal.ZERO)
                .partInscription(BigDecimal.ZERO)
                .montantRenflouementInscription(BigDecimal.ZERO)
                .montantRenflouementSolidarite(BigDecimal.ZERO)
                .nbMembresActifs(membresActifs)
                .build();
    }

    /**
     * Clôture l'exercice en cours : refusée avant la date de fin prévue ou s'il reste des
     * prêts en cours. Le renflouement de l'exercice est calculé au moment de la clôture.
     */
    public Exercice cloturerExercice() {
        Exercice active = exerciceRepository.findByStatut("en cours")
                .orElseThrow(() -> new IllegalStateException("Aucun exercice n'est en cours."));

        LocalDateTime maintenant = horloge.now();
        if (active.getDateFinPrevue() != null && maintenant.isBefore(active.getDateFinPrevue())) {
            throw new IllegalStateException("Impossible de clôturer l'exercice avant sa date de fin ("
                    + active.getDateFinPrevue().toLocalDate().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))
                    + ").");
        }

        if (pretRepository.existsByStatut("non rembourse")) {
            throw new IllegalStateException("Impossible de clôturer l'exercice s'il y a des prêts en cours.");
        }

        renflouementService.calculer(active);

        active.setStatut("ferme");
        active.setDateFermeture(maintenant);
        Exercice saved = exerciceRepository.save(active);

        log.info("[EXERCICE] Exercice clôturé (ID: {})", saved.getId());

        return saved;
    }

    public void supprimerExercice(String id) {
        Exercice exercice = exerciceRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Exercice introuvable."));

        if ("en cours".equals(exercice.getStatut()) || "ferme".equals(exercice.getStatut())) {
            throw new IllegalStateException(
                    "Impossible de supprimer un exercice en cours ou déjà clôturé.");
        }

        exerciceRepository.delete(exercice);
        log.info("[EXERCICE] Exercice supprimé (ID: {})", id);
    }
}
