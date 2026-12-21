package com.mutuelle.api.repository;

import com.mutuelle.api.entity.Renflouement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface RenflouementRepository extends JpaRepository<Renflouement, String> {
    List<Renflouement> findByMembreIdOrderByDateCalculAsc(String membreId);
    List<Renflouement> findByExercice_Id(String exerciceId);
    List<Renflouement> findAllByOrderByDateCalculDesc();
    boolean existsByExercice_Id(String exerciceId);
}
