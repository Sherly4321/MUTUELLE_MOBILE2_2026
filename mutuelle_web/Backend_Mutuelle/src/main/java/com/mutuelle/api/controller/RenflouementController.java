package com.mutuelle.api.controller;

import com.mutuelle.api.service.ExerciceService;
import com.mutuelle.api.service.RenflouementService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Renflouement annuel (Bilan réunion §3.2). Le calcul est effectué à la clôture de
 * l'exercice ; la simulation montre à l'avance les parts de l'exercice en cours.
 */
@RestController
@RequestMapping("/api/renflouements")
@CrossOrigin(origins = "*")
public class RenflouementController {

    @Autowired private RenflouementService renflouementService;
    @Autowired private ExerciceService exerciceService;

    @GetMapping
    public ResponseEntity<?> lister(@RequestParam(required = false) String exerciceId,
                                    @RequestParam(required = false) String membreId) {
        return ResponseEntity.ok(renflouementService.lister(exerciceId, membreId));
    }

    @GetMapping("/simulation")
    public ResponseEntity<?> simulation() {
        try {
            return ResponseEntity.ok(renflouementService.simuler(exerciceService.requireExerciceEnCours()));
        } catch (IllegalStateException e) {
            return Reponses.erreur(e);
        }
    }
}
