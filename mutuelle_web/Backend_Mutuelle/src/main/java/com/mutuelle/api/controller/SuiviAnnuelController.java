package com.mutuelle.api.controller;

import com.mutuelle.api.config.PolitiqueAcces;
import com.mutuelle.api.service.SuiviAnnuelService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Suivi annuel solidarité / renflouement (Bilan réunion §3.3).
 * Le bureau voit tous les membres ; un membre ne voit que sa ligne (paramètre membreId).
 */
@RestController
@RequestMapping("/api/exercices/{id}/suivi-annuel")
@CrossOrigin(origins = "*")
public class SuiviAnnuelController {

    @Autowired private SuiviAnnuelService suiviAnnuelService;
    @Autowired private PolitiqueAcces politiqueAcces;

    @GetMapping
    public ResponseEntity<?> suivi(HttpServletRequest requete, @PathVariable String id,
                                   @RequestParam(required = false) String membreId) {
        try {
            if (membreId == null || membreId.isBlank()) {
                politiqueAcces.exiger(requete, PolitiqueAcces.POSTES, "GET /api/exercices/{id}/suivi-annuel");
            } else {
                politiqueAcces.exigerPerimetreMembre(requete, membreId, "GET /api/exercices/{id}/suivi-annuel");
            }
            return ResponseEntity.ok(suiviAnnuelService.suivi(id, membreId));
        } catch (PolitiqueAcces.AccesRefuseException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("success", false, "message", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("success", false, "message", e.getMessage()));
        }
    }
}
