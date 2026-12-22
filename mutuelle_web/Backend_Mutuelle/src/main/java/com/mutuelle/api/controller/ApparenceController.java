package com.mutuelle.api.controller;

import com.mutuelle.api.service.ApparenceService;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Thème de la mutuelle (lot 10).
 * GET public (la page de connexion en a besoin) ; PUT réservé à la secrétaire générale.
 */
@RestController
@RequestMapping("/api/apparence")
public class ApparenceController {

    @Autowired private ApparenceService service;

    public record ModificationApparence(String posteId, String palette, String primaire) {}

    @GetMapping
    public ResponseEntity<ApparenceService.Apparence> lire() {
        return ResponseEntity.ok(service.lire());
    }

    @PutMapping
    public ResponseEntity<?> modifier(@RequestBody ModificationApparence req) {
        try {
            return ResponseEntity.ok(service.modifier(req.posteId(), req.palette(), req.primaire()));
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }
}
