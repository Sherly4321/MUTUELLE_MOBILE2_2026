package com.mutuelle.api.service;

import com.mutuelle.api.entity.Exercice;
import com.mutuelle.api.entity.SessionReunion;
import com.mutuelle.api.entity.StatutSession;
import com.mutuelle.api.repository.ExerciceRepository;
import com.mutuelle.api.repository.SessionReunionRepository;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sessions de la mutuelle (lot 11) : une réunion par mois pendant l'exercice.
 */
@Service
@Slf4j
public class SessionService {

    @Autowired private SessionReunionRepository sessionRepository;
    @Autowired private ExerciceRepository exerciceRepository;
    @Autowired private SimulationClock horloge;

    /**
     * Crée une session par mois entre le début et la fin de l'exercice, le jour du mois donné
     * (ramené au dernier jour pour les mois plus courts), à l'heure donnée.
     */
    @Transactional
    public List<SessionReunion> generer(Exercice exercice, int jour, int heure, String lieu) {
        if (exercice.getDateFinPrevue() == null) {
            return List.of();
        }
        int j = Math.max(1, Math.min(31, jour));
        List<SessionReunion> creees = new ArrayList<>();
        YearMonth mois = YearMonth.from(exercice.getDateOuverture());
        YearMonth dernier = YearMonth.from(exercice.getDateFinPrevue());
        int numero = 1;
        while (!mois.isAfter(dernier)) {
            LocalDateTime date = mois.atDay(Math.min(j, mois.lengthOfMonth())).atTime(Math.max(0, Math.min(23, heure)), 0);
            if (!date.isBefore(exercice.getDateOuverture().toLocalDate().atStartOfDay())
                    && !date.isAfter(exercice.getDateFinPrevue())) {
                creees.add(sessionRepository.save(SessionReunion.builder()
                        .id(UUID.randomUUID().toString())
                        .exerciceId(exercice.getId())
                        .numero(numero++)
                        .dateSession(date)
                        .lieu(lieu != null && !lieu.isBlank() ? lieu.trim() : null)
                        .build()));
            }
            mois = mois.plusMonths(1);
        }
        log.info("[SESSIONS] {} session(s) générée(s) pour l'exercice {}", creees.size(), exercice.getId());
        return creees;
    }

    public List<SessionReunion> lister(String exerciceId) {
        String id = exerciceId;
        if (id == null || id.isBlank()) {
            id = exerciceRepository.findByStatut("en cours").map(Exercice::getId).orElse(null);
        }
        return id == null ? List.of() : sessionRepository.findByExerciceIdOrderByNumeroAsc(id);
    }

    /** Ajoute une session à l'exercice en cours (réunion extraordinaire). */
    @Transactional
    public SessionReunion ajouter(LocalDateTime date, String lieu, String notes) {
        Exercice exercice = exerciceRepository.findByStatut("en cours")
                .orElseThrow(() -> new IllegalStateException("Aucun exercice n'est en cours."));
        verifierDansExercice(exercice, date);
        int numero = sessionRepository.findFirstByExerciceIdOrderByNumeroDesc(exercice.getId())
                .map(s -> s.getNumero() + 1).orElse(1);
        return sessionRepository.save(SessionReunion.builder()
                .id(UUID.randomUUID().toString())
                .exerciceId(exercice.getId())
                .numero(numero)
                .dateSession(date)
                .lieu(vide(lieu))
                .notes(vide(notes))
                .build());
    }

    /** Modifie la date, le lieu, les notes ou l'état d'une session de l'exercice en cours. */
    @Transactional
    public SessionReunion modifier(String id, LocalDateTime date, String lieu, String notes, String statut) {
        SessionReunion s = sessionRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Session introuvable."));
        Exercice exercice = exerciceRepository.findById(s.getExerciceId()).orElseThrow();
        if (!"en cours".equals(exercice.getStatut())) {
            throw new IllegalStateException("L'exercice de cette session est clôturé : elle fait partie de l'historique.");
        }
        if (date != null) {
            verifierDansExercice(exercice, date);
            s.setDateSession(date);
        }
        if (lieu != null) s.setLieu(vide(lieu));
        if (notes != null) s.setNotes(vide(notes));
        if (statut != null && !statut.isBlank()) {
            try {
                s.setStatut(StatutSession.valueOf(statut.trim().toUpperCase()));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("État de session inconnu : " + statut);
            }
        }
        return sessionRepository.save(s);
    }

    /** Session du mois en cours pour cet exercice, s'il y en a une (rattachement du journal). */
    public Optional<String> sessionDuMois(Exercice exercice) {
        if (exercice == null || exercice.getId() == null) return Optional.empty();
        YearMonth mois = YearMonth.from(horloge.now());
        return sessionRepository.findFirstByExerciceIdAndDateSessionBetweenOrderByDateSessionAsc(
                exercice.getId(), mois.atDay(1).atStartOfDay(), mois.atEndOfMonth().atTime(23, 59, 59))
                .map(SessionReunion::getId);
    }

    private static void verifierDansExercice(Exercice exercice, LocalDateTime date) {
        if (date == null) throw new IllegalArgumentException("La date de la session est obligatoire.");
        if (date.isBefore(exercice.getDateOuverture().toLocalDate().atStartOfDay())
                || (exercice.getDateFinPrevue() != null && date.isAfter(exercice.getDateFinPrevue()))) {
            throw new IllegalArgumentException("La session doit avoir lieu pendant l'exercice.");
        }
    }

    private static String vide(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }
}
