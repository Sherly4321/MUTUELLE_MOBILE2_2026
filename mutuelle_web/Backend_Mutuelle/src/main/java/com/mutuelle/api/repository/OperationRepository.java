package com.mutuelle.api.repository;

import com.mutuelle.api.entity.Operation;
import com.mutuelle.api.entity.SensOperation;
import com.mutuelle.api.entity.TypeOperation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Lectures du journal des opérations (lots L12 et L16).
 *
 * <p>Toutes les agrégations de bilan passent par ce dépôt : aucun total n'est
 * recomposé par le client (Contrat API API-02 §6.9).</p>
 */
@Repository
public interface OperationRepository extends JpaRepository<Operation, String> {

    /** Journal complet, du plus récent au plus ancien. */
    List<Operation> findAllByOrderByDateOperationDesc();

    /** Historique d'un membre (BF-20, BF-22). */
    List<Operation> findByMembreIdOrderByDateOperationDesc(String membreId);

    /** Écritures dont la référence commence par ce préfixe (ex. recouvrements sur l'épargne). */
    List<Operation> findByReferenceTypeStartingWith(String prefixe);

    /** Écritures filles d'une écriture parente (règle métier 4.3.2). */
    List<Operation> findByOperationParenteIdOrderByDateOperationAsc(String operationParenteId);

    /**
     * Protection contre le rejeu : une même ressource validée ne produit
     * qu'une seule écriture pour un type donné.
     */
    boolean existsByTypeOperationAndReferenceTypeAndReferenceId(
            TypeOperation typeOperation, String referenceType, String referenceId);

    /** Écriture déjà inscrite pour cette ressource, le cas échéant. */
    Optional<Operation> findFirstByTypeOperationAndReferenceTypeAndReferenceId(
            TypeOperation typeOperation, String referenceType, String referenceId);

    /**
     * Journal filtré. Un paramètre {@code null} neutralise le critère
     * correspondant : le filtrage se fait côté serveur, jamais côté client.
     */
    @Query("""
            SELECT o FROM Operation o
            WHERE (:type IS NULL OR o.typeOperation = :type)
              AND (:sens IS NULL OR o.sens = :sens)
              AND (:exerciceId IS NULL OR o.exercice.id = :exerciceId)
              AND (:sessionId IS NULL OR o.sessionId = :sessionId)
              AND (:debut IS NULL OR o.dateOperation >= :debut)
              AND (:fin IS NULL OR o.dateOperation <= :fin)
            ORDER BY o.dateOperation DESC
            """)
    List<Operation> rechercher(
            @Param("type") TypeOperation type,
            @Param("sens") SensOperation sens,
            @Param("exerciceId") String exerciceId,
            @Param("sessionId") String sessionId,
            @Param("debut") LocalDateTime debut,
            @Param("fin") LocalDateTime fin);

    /** Total des écritures d'un type, tous exercices confondus. */
    @Query("SELECT COALESCE(SUM(o.montant), 0) FROM Operation o WHERE o.typeOperation = :type")
    BigDecimal totalParType(@Param("type") TypeOperation type);

    /** Total des écritures d'un type pour un exercice donné. */
    @Query("""
            SELECT COALESCE(SUM(o.montant), 0) FROM Operation o
            WHERE o.typeOperation = :type AND o.exercice.id = :exerciceId
            """)
    BigDecimal totalParTypeEtExercice(@Param("type") TypeOperation type,
                                      @Param("exerciceId") String exerciceId);

    /** Total des écritures d'un type pour une session donnée. */
    @Query("""
            SELECT COALESCE(SUM(o.montant), 0) FROM Operation o
            WHERE o.typeOperation = :type AND o.sessionId = :sessionId
            """)
    BigDecimal totalParTypeEtSession(@Param("type") TypeOperation type,
                                     @Param("sessionId") String sessionId);

    /** Total par sens, tous exercices confondus. */
    @Query("SELECT COALESCE(SUM(o.montant), 0) FROM Operation o WHERE o.sens = :sens")
    BigDecimal totalParSens(@Param("sens") SensOperation sens);

    /** Total par sens pour un exercice donné. */
    @Query("""
            SELECT COALESCE(SUM(o.montant), 0) FROM Operation o
            WHERE o.sens = :sens AND o.exercice.id = :exerciceId
            """)
    BigDecimal totalParSensEtExercice(@Param("sens") SensOperation sens,
                                      @Param("exerciceId") String exerciceId);

    /** Total par sens pour une session donnée. */
    @Query("""
            SELECT COALESCE(SUM(o.montant), 0) FROM Operation o
            WHERE o.sens = :sens AND o.sessionId = :sessionId
            """)
    BigDecimal totalParSensEtSession(@Param("sens") SensOperation sens,
                                     @Param("sessionId") String sessionId);

    /**
     * Ventilation par nature : une ligne {@code [TypeOperation, SensOperation,
     * total, nombre]} par type rencontré, pour un exercice donné.
     */
    @Query("""
            SELECT o.typeOperation, o.sens, COALESCE(SUM(o.montant), 0), COUNT(o)
            FROM Operation o
            WHERE o.exercice.id = :exerciceId
            GROUP BY o.typeOperation, o.sens
            ORDER BY o.typeOperation
            """)
    List<Object[]> ventilationParExercice(@Param("exerciceId") String exerciceId);

    /** Ventilation par nature pour une session donnée. */
    @Query("""
            SELECT o.typeOperation, o.sens, COALESCE(SUM(o.montant), 0), COUNT(o)
            FROM Operation o
            WHERE o.sessionId = :sessionId
            GROUP BY o.typeOperation, o.sens
            ORDER BY o.typeOperation
            """)
    List<Object[]> ventilationParSession(@Param("sessionId") String sessionId);

    /** Ventilation par nature sur la totalité du journal. */
    @Query("""
            SELECT o.typeOperation, o.sens, COALESCE(SUM(o.montant), 0), COUNT(o)
            FROM Operation o
            GROUP BY o.typeOperation, o.sens
            ORDER BY o.typeOperation
            """)
    List<Object[]> ventilationGlobale();

    /** Première et dernière écriture d'un exercice, pour la période du bilan. */
    @Query("""
            SELECT MIN(o.dateOperation), MAX(o.dateOperation) FROM Operation o
            WHERE o.exercice.id = :exerciceId
            """)
    List<Object[]> periodeExercice(@Param("exerciceId") String exerciceId);

    /** Première et dernière écriture d'une session. */
    @Query("""
            SELECT MIN(o.dateOperation), MAX(o.dateOperation) FROM Operation o
            WHERE o.sessionId = :sessionId
            """)
    List<Object[]> periodeSession(@Param("sessionId") String sessionId);

    /** Première et dernière écriture du journal. */
    @Query("SELECT MIN(o.dateOperation), MAX(o.dateOperation) FROM Operation o")
    List<Object[]> periodeGlobale();
}
