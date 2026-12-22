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
    private SessionService sessionService;

    @Autowired
    private NotificationService notificationService;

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

    /**
     * Ouverture par la secrétaire générale (lot 11) : dates de début et de fin obligatoires,
     * sessions mensuelles générées. Les emprunts encore en cours, reportés de l'exercice
     * précédent, n'empêchent pas l'ouverture.
     *
     * @param jourSession jour du mois des réunions (1 à 31)
     * @param heureSession heure des réunions (0 à 23)
     * @param lieu        lieu habituel des réunions, facultatif
     */
    @Transactional
    public ExerciceCreationResponse ouvrirExerciceParametre(LocalDateTime dateDebut, LocalDateTime dateFin,
                                                            Integer jourSession, Integer heureSession, String lieu) {
        if (dateDebut == null || dateFin == null) {
            throw new IllegalArgumentException("Indiquez la date de début et la date de fin de l'exercice.");
        }
        if (jourSession != null && (jourSession < 1 || jourSession > 31)) {
            throw new IllegalArgumentException("Le jour des réunions doit être compris entre 1 et 31.");
        }
        long reportes = pretRepository.countByStatut("non rembourse");
        ExerciceCreationResponse r = ouvrirExercice(true, dateDebut, dateFin);
        sessionService.generer(r.getExercice(), jourSession != null ? jourSession : dateDebut.getDayOfMonth(),
                heureSession != null ? heureSession : 10, lieu);
        if (reportes > 0) {
            log.info("[EXERCICE] {} emprunt(s) en cours reporté(s) sur le nouvel exercice.", reportes);
        }
        return r;
    }

    /**
     * Clôture automatique (lot 11) : à la date de fin prévue, l'exercice en cours se clôture
     * de lui-même, même s'il reste des emprunts ; ceux-ci restent dus et sont reportés sur
     * l'exercice suivant. La secrétaire générale est prévenue.
     *
     * @return l'exercice clôturé, ou vide si aucun n'est arrivé à sa date de fin
     */
    @Transactional
    public Optional<Exercice> verifierClotureAutomatique() {
        Optional<Exercice> enCours = exerciceRepository.findByStatut("en cours");
        if (enCours.isEmpty()) return Optional.empty();
        Exercice active = enCours.get();
        LocalDateTime maintenant = horloge.now();
        if (active.getDateFinPrevue() == null || maintenant.isBefore(active.getDateFinPrevue())) {
            return Optional.empty();
        }
        renflouementService.calculer(active);
        active.setStatut("ferme");
        active.setDateFermeture(maintenant);
        Exercice saved = exerciceRepository.save(active);

        long reportes = pretRepository.countByStatut("non rembourse");
        String fin = active.getDateFinPrevue().toLocalDate().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"));
        try {
            notificationService.notifierPoste("SG", "Exercice clôturé automatiquement",
                    "L'exercice arrivé à sa date de fin (" + fin + ") est clôturé et le renflouement calculé."
                            + (reportes > 0 ? " " + reportes + " emprunt(s) non remboursé(s) sont reportés sur le prochain exercice." : "")
                            + " Vous pouvez ouvrir le nouvel exercice.",
                    "exercices");
        } catch (RuntimeException e) {
            log.warn("[EXERCICE] Notification de clôture non enregistrée : {}", e.getMessage());
        }
        log.info("[EXERCICE] Exercice {} clôturé automatiquement ({} emprunt(s) reporté(s)).", saved.getId(), reportes);
        return Optional.of(saved);
    }

    /**
     * Exercice ouvert avant le lot 11, sans date de fin : la secrétaire générale fixe une fois
     * la date de fin (dans le futur) et les réunions mensuelles. Une date de fin déjà fixée
     * ne peut pas être modifiée : la clôture anticipée reste impossible.
     */
    @Transactional
    public Exercice parametrerExerciceEnCours(LocalDateTime dateFin, Integer jourSession, Integer heureSession, String lieu) {
        Exercice active = exerciceRepository.findByStatut("en cours")
                .orElseThrow(() -> new IllegalStateException("Aucun exercice n'est en cours."));
        if (active.getDateFinPrevue() != null) {
            throw new IllegalStateException("La date de fin de cet exercice est déjà fixée : elle ne peut plus être modifiée.");
        }
        if (dateFin == null || !dateFin.isAfter(horloge.now()) || !dateFin.isAfter(active.getDateOuverture())) {
            throw new IllegalArgumentException("La date de fin doit être postérieure à aujourd'hui et au début de l'exercice.");
        }
        if (jourSession != null && (jourSession < 1 || jourSession > 31)) {
            throw new IllegalArgumentException("Le jour des réunions doit être compris entre 1 et 31.");
        }
        active.setDateFinPrevue(dateFin);
        Exercice saved = exerciceRepository.save(active);
        if (sessionService.lister(saved.getId()).isEmpty()) {
            sessionService.generer(saved, jourSession != null ? jourSession : saved.getDateOuverture().getDayOfMonth(),
                    heureSession != null ? heureSession : 10, lieu);
        }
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
