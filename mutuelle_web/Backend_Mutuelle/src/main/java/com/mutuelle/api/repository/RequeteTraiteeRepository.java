package com.mutuelle.api.repository;

import com.mutuelle.api.entity.RequeteTraitee;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

public interface RequeteTraiteeRepository extends JpaRepository<RequeteTraitee, String> {

    @Modifying
    @Transactional
    @Query("DELETE FROM RequeteTraitee r WHERE r.dateTraitement < :avant")
    int purger(@Param("avant") LocalDateTime avant);
}
