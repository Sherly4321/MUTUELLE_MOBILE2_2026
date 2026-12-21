package com.mutuelle.api.repository;

import com.mutuelle.api.entity.RepartitionInteret;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface RepartitionInteretRepository extends JpaRepository<RepartitionInteret, String> {
    boolean existsByMois(String mois);
    List<RepartitionInteret> findAllByOrderByMoisDesc();
}
