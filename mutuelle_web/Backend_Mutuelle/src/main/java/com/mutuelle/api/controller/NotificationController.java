package com.mutuelle.api.controller;

import com.mutuelle.api.service.NotificationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Notifications (Bilan réunion §3.12).
 * Tant que le jeton d'identité (lot L1) n'existe pas, le destinataire est passé en paramètre :
 * membreId pour un membre, role (SG, PR, TR) pour un poste ; les deux pour l'occupant d'un poste.
 */
@RestController
@RequestMapping("/api/notifications")
@CrossOrigin(origins = "*")
public class NotificationController {

    @Autowired private NotificationService notificationService;

    @GetMapping
    public ResponseEntity<?> lister(@RequestParam(required = false) String membreId,
                                    @RequestParam(required = false) String role) {
        try {
            return ResponseEntity.ok(notificationService.lister(membreId, role));
        } catch (IllegalArgumentException e) {
            return Reponses.erreur(e);
        }
    }

    @PostMapping("/{id}/lu")
    public ResponseEntity<?> marquerLu(@PathVariable String id) {
        try {
            return ResponseEntity.ok(notificationService.marquerLu(id));
        } catch (IllegalArgumentException e) {
            return Reponses.erreur(e);
        }
    }

    @PostMapping("/tout-lu")
    public ResponseEntity<?> toutMarquerLu(@RequestParam(required = false) String membreId,
                                           @RequestParam(required = false) String role) {
        try {
            return ResponseEntity.ok(Map.of("success", true, "nombre", notificationService.toutMarquerLu(membreId, role)));
        } catch (IllegalArgumentException e) {
            return Reponses.erreur(e);
        }
    }
}
