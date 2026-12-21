package com.mutuelle.api.controller;

import com.mutuelle.api.service.InteretService;
import com.mutuelle.api.service.ParametresGenerauxService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

/** Répartition mensuelle des intérêts de l'épargne (Bilan réunion §3.7). */
@RestController
@RequestMapping("/api/interets")
@CrossOrigin(origins = "*")
public class InteretController {

    @Autowired private InteretService interetService;
    @Autowired private ParametresGenerauxService parametresGenerauxService;

    /** Intérêts en attente et historique des répartitions. */
    @GetMapping
    public ResponseEntity<?> etat() {
        Map<String, Object> corps = new LinkedHashMap<>();
        corps.put("interetsARepartir", parametresGenerauxService.getParametres().getInteretsARepartir());
        corps.put("repartitions", interetService.historique());
        return ResponseEntity.ok(corps);
    }

    /** Lance la répartition du mois écoulé (sans effet si elle a déjà eu lieu). */
    @PostMapping("/repartir")
    public ResponseEntity<?> repartir() {
        try {
            return interetService.repartirMoisEcoule()
                    .<ResponseEntity<?>>map(ResponseEntity::ok)
                    .orElseGet(() -> Reponses.erreur(new IllegalStateException("Les intérêts du mois écoulé ont déjà été répartis.")));
        } catch (IllegalStateException e) {
            return Reponses.erreur(e);
        }
    }
}
