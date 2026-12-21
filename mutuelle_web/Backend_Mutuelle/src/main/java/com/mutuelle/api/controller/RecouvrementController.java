package com.mutuelle.api.controller;

import com.mutuelle.api.service.RecouvrementService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** Recouvrement des dettes de solidarité et de renflouement sur l'épargne (Bilan réunion §3.9). */
@RestController
@RequestMapping("/api/membres")
@CrossOrigin(origins = "*")
public class RecouvrementController {

    @Autowired private RecouvrementService recouvrementService;

    @PostMapping("/{id}/recouvrer-sur-epargne")
    public ResponseEntity<?> recouvrer(@PathVariable String id) {
        try {
            return ResponseEntity.ok(recouvrementService.recouvrerSurEpargne(id));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return Reponses.erreur(e);
        }
    }
}
