package com.mutuelle.api.service;

import com.mutuelle.api.entity.Notification;
import com.mutuelle.api.repository.NotificationRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Notifications de l'application (Bilan réunion §3.12) : information du SG et du membre
 * après une demande d'adhésion, messages du bureau, etc.
 */
@Service
@Slf4j
public class NotificationService {

    private static final Set<String> ROLES = Set.of("SG", "PR", "TR");

    @Autowired private NotificationRepository notificationRepository;
    @Autowired private SimulationClock horloge;

    public Notification notifierMembre(String membreId, String titre, String message, String lien) {
        return enregistrer(membreId, null, titre, message, lien);
    }

    public Notification notifierPoste(String role, String titre, String message, String lien) {
        if (!ROLES.contains(role)) {
            throw new IllegalArgumentException("Poste inconnu : " + role);
        }
        return enregistrer(null, role, titre, message, lien);
    }

    public List<Notification> lister(String membreId, String role) {
        String r = normaliserRole(role);
        if ((membreId == null || membreId.isBlank()) && r == null) {
            throw new IllegalArgumentException("Indiquez le membre ou le poste destinataire.");
        }
        return notificationRepository.pour(vide(membreId), r);
    }

    @Transactional
    public Notification marquerLu(String id) {
        Notification n = notificationRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Cette notification n'existe pas."));
        n.setLu(true);
        return notificationRepository.save(n);
    }

    @Transactional
    public int toutMarquerLu(String membreId, String role) {
        String r = normaliserRole(role);
        if ((membreId == null || membreId.isBlank()) && r == null) {
            throw new IllegalArgumentException("Indiquez le membre ou le poste destinataire.");
        }
        return notificationRepository.toutMarquerLu(vide(membreId), r);
    }

    private Notification enregistrer(String membreId, String role, String titre, String message, String lien) {
        Notification n = notificationRepository.save(Notification.builder()
                .id(UUID.randomUUID().toString())
                .destinataireMembreId(membreId)
                .destinataireRole(role)
                .titre(titre)
                .message(message)
                .lien(lien)
                .lu(false)
                .dateCreation(horloge.now())
                .build());
        log.info("[NOTIFICATION] {} → {}", titre, membreId != null ? "membre " + membreId : role);
        return n;
    }

    private static String normaliserRole(String role) {
        if (role == null || role.isBlank()) {
            return null;
        }
        String r = role.trim().toUpperCase();
        if (!ROLES.contains(r)) {
            throw new IllegalArgumentException("Poste inconnu : " + role);
        }
        return r;
    }

    private static String vide(String s) {
        return s == null || s.isBlank() ? null : s;
    }
}
