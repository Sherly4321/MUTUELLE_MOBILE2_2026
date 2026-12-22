package com.mutuelle.api.service;

import com.mutuelle.api.entity.*;
import com.mutuelle.api.repository.OperationRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Journal des opérations — lot L16 (besoins BF-20, BF-21, BF-22).
 *
 * <p>Point d'entrée unique pour inscrire une écriture financière. Les autres
 * services appellent {@link #enregistrer} <strong>au moment de la validation
 * d'une opération</strong>, jamais à la création d'une demande : une demande
 * en attente ou refusée n'apparaît jamais comme mouvement financier
 * (Contrat API API-02 §6.10).</p>
 *
 * <p>L'écriture participe à la transaction de l'opération d'origine
 * ({@link Propagation#MANDATORY} n'est pas imposé pour laisser les tests
 * appeler le service directement, mais l'appel se fait toujours à l'intérieur
 * d'un service transactionnel) : si l'opération échoue, aucune écriture n'est
 * persistée, conformément à l'exigence d'atomicité du rapport.</p>
 *
 * <p>Résistance au rejeu : une même ressource validée ne produit qu'une seule
 * écriture pour un type donné. Le contrôle est fait ici <em>et</em> par
 * l'index unique {@code uk_operations_reference} de la migration V23.</p>
 */
@Service
@Slf4j
public class JournalOperationService {

    /** Rattachement des écritures à la session du mois (lot 11). */
    @org.springframework.beans.factory.annotation.Autowired
    private SessionService sessionService;


    @Autowired
    private OperationRepository operationRepository;

    @Autowired
    private SimulationClock horloge;

    /**
     * Inscrit une écriture au journal.
     *
     * @param type        nature de l'écriture ; porte son sens et sa caisse par défaut
     * @param montant     montant strictement positif
     * @param membre      membre concerné, ou {@code null} pour une écriture de mutuelle
     * @param exercice    exercice de rattachement, obligatoire
     * @param sessionId   session de rattachement, ou {@code null}
     * @param referenceType nature de la ressource d'origine (versement, sortie…)
     * @param referenceId   identifiant de la ressource d'origine
     * @param parenteId   écriture parente éventuelle (règle métier 4.3.2)
     * @param libelle     libellé lisible, repris tel quel dans l'historique
     * @return l'écriture persistée, ou l'écriture déjà inscrite en cas de rejeu
     */
    @Transactional(propagation = Propagation.REQUIRED)
    public Operation enregistrer(TypeOperation type,
                                 BigDecimal montant,
                                 Membre membre,
                                 Exercice exercice,
                                 String sessionId,
                                 String referenceType,
                                 String referenceId,
                                 String parenteId,
                                 String libelle) {
        return enregistrerDansCaisse(type, null, montant, membre, exercice, sessionId,
                referenceType, referenceId, parenteId, libelle);
    }

    /**
     * Comme {@link #enregistrer(TypeOperation, BigDecimal, Membre, Exercice, String, String, String, String, String)},
     * mais en précisant la caisse mouvementée lorsqu'elle diffère de la caisse par
     * défaut du type (ventilation d'un renflouement entre Solidarité et Inscription,
     * recouvrement d'une dette sur l'épargne).
     *
     * @param caisse caisse mouvementée, ou {@code null} pour la caisse par défaut du type
     */
    @Transactional(propagation = Propagation.REQUIRED)
    public Operation enregistrerDansCaisse(TypeOperation type,
                                           CaisseOperation caisse,
                                           BigDecimal montant,
                                           Membre membre,
                                           Exercice exercice,
                                           String sessionId,
                                           String referenceType,
                                           String referenceId,
                                           String parenteId,
                                           String libelle) {

        if (type == null) {
            throw new IllegalArgumentException("Le type d'opération est obligatoire pour écrire au journal.");
        }
        if (exercice == null) {
            throw new IllegalArgumentException("Aucun exercice de rattachement : écriture refusée.");
        }
        if (montant == null || montant.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(
                    "Le montant d'une écriture du journal doit être strictement positif (reçu : " + montant + ").");
        }

        if (referenceId != null && referenceType != null
                && operationRepository.existsByTypeOperationAndReferenceTypeAndReferenceId(
                        type, referenceType, referenceId)) {
            log.warn("[JOURNAL - REJEU] Écriture {} déjà inscrite pour {} {} : aucune nouvelle écriture.",
                    type, referenceType, referenceId);
            return operationRepository
                    .findFirstByTypeOperationAndReferenceTypeAndReferenceId(type, referenceType, referenceId)
                    .orElse(null);
        }

        Operation operation = Operation.builder()
                .id(UUID.randomUUID().toString())
                .typeOperation(type)
                .sens(type.getSensParDefaut())
                .caisse(caisse != null ? caisse : type.getCaisseParDefaut())
                .montant(montant)
                .membre(membre)
                .exercice(exercice)
                .sessionId(sessionId != null ? sessionId : sessionService.sessionDuMois(exercice).orElse(null))
                .referenceType(referenceType)
                .referenceId(referenceId)
                .operationParenteId(parenteId)
                .libelle(libelle)
                .dateOperation(horloge.now())
                .build();

        Operation enregistree = operationRepository.save(operation);

        log.info("[JOURNAL] Écriture {} {} de {} (membre: {}, exercice: {}, référence: {} {}, parente: {})",
                enregistree.getTypeOperation(), enregistree.getSens(), enregistree.getMontant(),
                membre != null ? membre.getCouriel() : "mutuelle",
                exercice.getId(), referenceType, referenceId, parenteId);

        return enregistree;
    }

    /**
     * Variante courante : écriture nominative rattachée à une ressource, sans
     * session connue ni écriture parente.
     */
    @Transactional(propagation = Propagation.REQUIRED)
    public Operation enregistrer(TypeOperation type,
                                 BigDecimal montant,
                                 Membre membre,
                                 Exercice exercice,
                                 String referenceType,
                                 String referenceId,
                                 String libelle) {
        return enregistrer(type, montant, membre, exercice, null, referenceType, referenceId, null, libelle);
    }

    // ─────────────────────────────── Lectures ───────────────────────────────

    /** Journal complet, du plus récent au plus ancien. */
    @Transactional(readOnly = true)
    public List<Operation> journalComplet() {
        return operationRepository.findAllByOrderByDateOperationDesc();
    }

    /** Journal filtré ; tout critère {@code null} est neutralisé. */
    @Transactional(readOnly = true)
    public List<Operation> rechercher(TypeOperation type,
                                      SensOperation sens,
                                      String exerciceId,
                                      String sessionId,
                                      LocalDateTime debut,
                                      LocalDateTime fin) {
        return operationRepository.rechercher(type, sens, exerciceId, sessionId, debut, fin);
    }

    /** Historique d'un membre (BF-20, BF-22). */
    @Transactional(readOnly = true)
    public List<Operation> historiqueDuMembre(String membreId) {
        return operationRepository.findByMembreIdOrderByDateOperationDesc(membreId);
    }

    /** Détail d'une écriture. */
    @Transactional(readOnly = true)
    public Operation parId(String id) {
        return operationRepository.findById(id).orElse(null);
    }

    /** Écritures filles d'une écriture parente (règle métier 4.3.2). */
    @Transactional(readOnly = true)
    public List<Operation> ecrituresFilles(String parenteId) {
        return operationRepository.findByOperationParenteIdOrderByDateOperationAsc(parenteId);
    }
}
