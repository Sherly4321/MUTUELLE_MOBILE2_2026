package com.mutuelle.api.repository;

import com.mutuelle.api.entity.DemandeAdhesion;
import com.mutuelle.api.entity.StatutAdhesion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DemandeAdhesionRepository extends JpaRepository<DemandeAdhesion, String> {

    List<DemandeAdhesion> findAllByOrderByDateDemandeDesc();

    List<DemandeAdhesion> findByStatutOrderByDateDemandeDesc(StatutAdhesion statut);

    boolean existsByCourielIgnoreCaseAndStatut(String couriel, StatutAdhesion statut);

    boolean existsByTelephoneAndStatut(String telephone, StatutAdhesion statut);
}
