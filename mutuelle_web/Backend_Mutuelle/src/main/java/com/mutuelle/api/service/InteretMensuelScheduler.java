package com.mutuelle.api.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Répartition automatique des intérêts du mois écoulé : au démarrage (rattrapage si le serveur
 * était en veille) puis chaque jour à 6 h 30. Un mois n'est jamais réparti deux fois.
 */
@Component
public class InteretMensuelScheduler {

    private static final Logger log = LoggerFactory.getLogger(InteretMensuelScheduler.class);

    private final InteretService interetService;

    public InteretMensuelScheduler(InteretService interetService) {
        this.interetService = interetService;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void auDemarrage() {
        executer("démarrage");
    }

    @Scheduled(cron = "0 30 6 * * *")
    public void chaqueJour() {
        executer("tâche quotidienne");
    }

    private void executer(String origine) {
        try {
            interetService.repartirMoisEcoule().ifPresentOrElse(
                    r -> log.info("[INTERETS] ({}) Mois {} réparti.", origine, r.getMois()),
                    () -> log.debug("[INTERETS] ({}) Mois écoulé déjà réparti.", origine));
        } catch (RuntimeException e) {
            log.error("[INTERETS] Répartition ({}) impossible : {}", origine, e.getMessage());
        }
    }
}
