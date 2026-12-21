package com.mutuelle.api.repository;

import com.mutuelle.api.entity.Depense;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface DepenseRepository extends JpaRepository<Depense, String> {
    List<Depense> findByExerciceIdOrderByDateDepenseDesc(String exerciceId);
    List<Depense> findAllByOrderByDateDepenseDesc();
}
