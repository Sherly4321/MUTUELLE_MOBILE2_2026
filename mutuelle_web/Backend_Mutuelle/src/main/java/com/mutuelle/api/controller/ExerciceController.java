package com.mutuelle.api.controller;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;

import com.mutuelle.api.dto.ExerciceCreationResponse;
import com.mutuelle.api.entity.Exercice;
import com.mutuelle.api.service.ExerciceService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/exercices")
@CrossOrigin(origins = "*")
public class ExerciceController {

    @Autowired
    private ExerciceService exerciceService;

    @GetMapping("/en-cours")
    public ResponseEntity<Exercice> getExerciceEnCours() {
        return exerciceService.getExerciceEnCours()
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.noContent().build());
    }

    @GetMapping
    public ResponseEntity<List<Exercice>> listerExercices() {
        return ResponseEntity.ok(exerciceService.listerExercices());
    }

    /**
     * Ouverture par la secrétaire générale : dates obligatoires (ISO, ex. 2027-01-01),
     * jour et heure des réunions mensuelles, lieu habituel.
     */
    public record OuvertureRequest(String dateDebut, String dateFin, Integer jourSession, Integer heureSession, String lieu) {}

    @PostMapping("/ouvrir")
    public ResponseEntity<?> ouvrirExercice(@RequestBody(required = false) OuvertureRequest request) {
        return ouvrir(false, request);
    }

    @PostMapping("/ouvrir-force")
    public ResponseEntity<?> ouvrirExerciceForce(@RequestBody(required = false) OuvertureRequest request) {
        return ouvrir(true, request);
    }

    private ResponseEntity<?> ouvrir(boolean force, OuvertureRequest request) {
        try {
            LocalDateTime debut = request != null ? parseDate(request.dateDebut(), false) : null;
            LocalDateTime fin = request != null ? parseDate(request.dateFin(), true) : null;
            ExerciceCreationResponse response = exerciceService.ouvrirExerciceParametre(debut, fin,
                    request != null ? request.jourSession() : null,
                    request != null ? request.heureSession() : null,
                    request != null ? request.lieu() : null);
            return ResponseEntity.ok(response);
        } catch (IllegalStateException | IllegalArgumentException e) {
            return Reponses.erreur(e);
        }
    }

    private static LocalDateTime parseDate(String valeur, boolean finDeJournee) {
        if (valeur == null || valeur.isBlank()) return null;
        try {
            if (valeur.length() <= 10) {
                LocalDate d = LocalDate.parse(valeur);
                return finDeJournee ? d.atTime(23, 59, 59) : d.atStartOfDay();
            }
            return LocalDateTime.parse(valeur);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Date invalide : " + valeur + " (format attendu AAAA-MM-JJ).");
        }
    }

    /** Date de fin et réunions d'un exercice ouvert sans date de fin (une seule fois). */
    @PostMapping("/en-cours/parametrer")
    public ResponseEntity<?> parametrer(@RequestBody OuvertureRequest request) {
        try {
            return ResponseEntity.ok(exerciceService.parametrerExerciceEnCours(
                    request != null ? parseDate(request.dateFin(), true) : null,
                    request != null ? request.jourSession() : null,
                    request != null ? request.heureSession() : null,
                    request != null ? request.lieu() : null));
        } catch (IllegalStateException | IllegalArgumentException e) {
            return Reponses.erreur(e);
        }
    }

    /** La clôture manuelle n'existe plus : l'exercice se clôture de lui-même à sa date de fin. */
    @PostMapping("/cloturer")
    public ResponseEntity<?> cloturerExercice() {
        return ResponseEntity.status(org.springframework.http.HttpStatus.FORBIDDEN).body(java.util.Map.of(
                "success", false,
                "message", "L'exercice se clôture automatiquement à sa date de fin ; personne ne peut le clôturer avant."));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> supprimerExercice(@PathVariable String id) {
        try {
            exerciceService.supprimerExercice(id);
            return ResponseEntity.ok().build();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }
}
