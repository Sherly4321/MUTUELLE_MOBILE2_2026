package com.mutuelle.api.controller;

import com.mutuelle.api.config.PolitiqueAcces;
import com.mutuelle.api.entity.SessionReunion;
import com.mutuelle.api.service.SessionService;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** Sessions (réunions mensuelles) d'un exercice — lot 11. Modifications : secrétaire générale. */
@RestController
@RequestMapping("/api/sessions")
public class SessionController {

    @Autowired private SessionService service;
    @Autowired private PolitiqueAcces politiqueAcces;

    public record SessionRequest(String date, String lieu, String notes, String statut) {}

    @GetMapping
    public ResponseEntity<List<SessionReunion>> lister(@RequestParam(required = false) String exerciceId) {
        return ResponseEntity.ok(service.lister(exerciceId));
    }

    @PostMapping
    public ResponseEntity<?> ajouter(HttpServletRequest requete, @RequestBody SessionRequest req) {
        try {
            politiqueAcces.exiger(requete, java.util.Set.of(PolitiqueAcces.Role.SG), "POST /api/sessions");
            return ResponseEntity.ok(service.ajouter(date(req.date()), req.lieu(), req.notes()));
        } catch (PolitiqueAcces.AccesRefuseException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> modifier(HttpServletRequest requete, @PathVariable String id, @RequestBody SessionRequest req) {
        try {
            politiqueAcces.exiger(requete, java.util.Set.of(PolitiqueAcces.Role.SG), "PUT /api/sessions/{id}");
            return ResponseEntity.ok(service.modifier(id, req.date() == null ? null : date(req.date()), req.lieu(), req.notes(), req.statut()));
        } catch (PolitiqueAcces.AccesRefuseException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    private static LocalDateTime date(String v) {
        if (v == null || v.isBlank()) throw new IllegalArgumentException("La date de la session est obligatoire.");
        try {
            return v.length() <= 10 ? LocalDate.parse(v).atTime(10, 0) : LocalDateTime.parse(v);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Date invalide : " + v + " (format attendu AAAA-MM-JJ ou AAAA-MM-JJTHH:MM).");
        }
    }
}
