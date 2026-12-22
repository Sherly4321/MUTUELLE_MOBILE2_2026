package com.mutuelle.api.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Clôture automatique de l'exercice à sa date de fin (lot 11) : vérifiée chaque heure. */
@Component
@Slf4j
public class ClotureExerciceScheduler {

    @Autowired private ExerciceService exerciceService;

    @Scheduled(cron = "0 5 * * * *")
    public void verifier() {
        try {
            exerciceService.verifierClotureAutomatique();
        } catch (RuntimeException e) {
            log.error("[EXERCICE] Clôture automatique impossible : {}", e.getMessage());
        }
    }
}
