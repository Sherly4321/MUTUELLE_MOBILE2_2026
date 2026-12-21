package com.mutuelle.api.controller;

import com.mutuelle.api.config.PolitiqueAcces;
import com.mutuelle.api.dto.DemandeAdhesionRequest;
import com.mutuelle.api.entity.StatutAdhesion;
import com.mutuelle.api.service.AdhesionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Demandes d'adhésion (Bilan réunion §3.11).
 * POST /api/adhesions est public (lien transmis aux candidats) ; le reste est réservé au SG.
 */
@RestController
@RequestMapping("/api/adhesions")
@CrossOrigin(origins = "*")
public class AdhesionController {

    private static final Set<PolitiqueAcces.Role> SG = Set.of(PolitiqueAcces.Role.SG);

    @Autowired private AdhesionService adhesionService;
    @Autowired private PolitiqueAcces politiqueAcces;

    /** Public : un candidat soumet sa demande. */
    @PostMapping
    public ResponseEntity<?> soumettre(@Valid @RequestBody DemandeAdhesionRequest request) {
        try {
            return ResponseEntity.status(HttpStatus.CREATED).body(adhesionService.soumettre(request));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return Reponses.erreur(e);
        }
    }

    @GetMapping
    public ResponseEntity<?> lister(HttpServletRequest requete, @RequestParam(required = false) String statut) {
        try {
            politiqueAcces.exiger(requete, PolitiqueAcces.POSTES, "GET /api/adhesions");
            StatutAdhesion s = statut == null || statut.isBlank() ? null : StatutAdhesion.valueOf(statut.toUpperCase());
            return ResponseEntity.ok(adhesionService.lister(s));
        } catch (PolitiqueAcces.AccesRefuseException e) {
            return refus(e);
        } catch (IllegalArgumentException e) {
            return Reponses.erreur(new IllegalArgumentException("Statut inconnu : " + statut));
        }
    }

    @PostMapping("/{id}/valider")
    public ResponseEntity<?> valider(HttpServletRequest requete, @PathVariable String id) {
        try {
            politiqueAcces.exiger(requete, SG, "POST /api/adhesions/{id}/valider");
            AdhesionService.Validation v = adhesionService.valider(id);
            Map<String, Object> corps = new LinkedHashMap<>();
            corps.put("success", true);
            corps.put("message", "Adhésion validée : le compte du membre a été créé.");
            corps.put("demande", v.demande());
            corps.put("membre", v.membre());
            return ResponseEntity.ok(corps);
        } catch (PolitiqueAcces.AccesRefuseException e) {
            return refus(e);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return Reponses.erreur(e);
        }
    }

    @PostMapping("/{id}/rejeter")
    public ResponseEntity<?> rejeter(HttpServletRequest requete, @PathVariable String id,
                                     @RequestBody(required = false) Map<String, String> corps) {
        try {
            politiqueAcces.exiger(requete, SG, "POST /api/adhesions/{id}/rejeter");
            return ResponseEntity.ok(adhesionService.rejeter(id, corps != null ? corps.get("motif") : null));
        } catch (PolitiqueAcces.AccesRefuseException e) {
            return refus(e);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return Reponses.erreur(e);
        }
    }

    private ResponseEntity<?> refus(PolitiqueAcces.AccesRefuseException e) {
        Map<String, Object> corps = new LinkedHashMap<>();
        corps.put("success", false);
        corps.put("message", e.getMessage());
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(corps);
    }
}
