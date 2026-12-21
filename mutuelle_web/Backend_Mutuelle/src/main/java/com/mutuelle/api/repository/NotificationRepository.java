package com.mutuelle.api.repository;

import com.mutuelle.api.entity.Notification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, String> {

    @Query("""
            SELECT n FROM Notification n
            WHERE (:membreId IS NOT NULL AND n.destinataireMembreId = :membreId)
               OR (:role IS NOT NULL AND n.destinataireRole = :role)
            ORDER BY n.dateCreation DESC
            """)
    List<Notification> pour(@Param("membreId") String membreId, @Param("role") String role);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Notification n SET n.lu = true
            WHERE n.lu = false
              AND ((:membreId IS NOT NULL AND n.destinataireMembreId = :membreId)
                OR (:role IS NOT NULL AND n.destinataireRole = :role))
            """)
    int toutMarquerLu(@Param("membreId") String membreId, @Param("role") String role);
}
