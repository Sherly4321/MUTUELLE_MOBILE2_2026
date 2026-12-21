package com.mutuelle.api.controller;

import com.mutuelle.api.entity.NatureDepense;
import com.mutuelle.api.service.DepenseService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;

/** Dépenses de fonctionnement (agapé, prime du bureau, autres) sur la caisse d'inscription. */
@RestController
@RequestMapping("/api/depenses")
@CrossOrigin(origins = "*")
public class DepenseController {

    public record DepenseRequest(String nature, BigDecimal montant, String libelle) {}

    @Autowired
    private DepenseService depenseService;

    @GetMapping
    public ResponseEntity<?> lister(@RequestParam(required = false) String exerciceId) {
        return ResponseEntity.ok(depenseService.lister(exerciceId));
    }

    @PostMapping
    public ResponseEntity<?> enregistrer(@RequestBody DepenseRequest request) {
        try {
            NatureDepense nature = request.nature() == null ? null
                    : NatureDepense.valueOf(request.nature().trim().toUpperCase());
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(depenseService.enregistrer(nature, request.montant(), request.libelle()));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return Reponses.erreur(e);
        }
    }
}
