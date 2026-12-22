package com.mutuelle.api.repository;

import com.mutuelle.api.entity.SessionReunion;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SessionReunionRepository extends JpaRepository<SessionReunion, String> {
    List<SessionReunion> findByExerciceIdOrderByNumeroAsc(String exerciceId);

    Optional<SessionReunion> findFirstByExerciceIdAndDateSessionBetweenOrderByDateSessionAsc(
            String exerciceId, LocalDateTime debut, LocalDateTime fin);

    Optional<SessionReunion> findFirstByExerciceIdOrderByNumeroDesc(String exerciceId);
}
