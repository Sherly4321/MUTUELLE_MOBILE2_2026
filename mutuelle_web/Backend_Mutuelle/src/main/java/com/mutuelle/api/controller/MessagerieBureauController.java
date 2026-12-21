package com.mutuelle.api.controller;

import com.mutuelle.api.config.PolitiqueAcces;
import com.mutuelle.api.service.MessagerieBureauService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.Map;

/** Messagerie du bureau (Bilan réunion §3.12), réservée aux postes. */
@RestController
@RequestMapping("/api/bureau/messages")
@CrossOrigin(origins = "*")
public class MessagerieBureauController {

    @Autowired private MessagerieBureauService messagerie;
    @Autowired private PolitiqueAcces politiqueAcces;

    @GetMapping
    public ResponseEntity<?> lister(HttpServletRequest requete,
                                    @RequestParam(required = false)
                                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime depuis) {
        try {
            politiqueAcces.exiger(requete, PolitiqueAcces.POSTES, "GET /api/bureau/messages");
            return ResponseEntity.ok(messagerie.lister(depuis));
        } catch (PolitiqueAcces.AccesRefuseException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("success", false, "message", e.getMessage()));
        }
    }

    /** Corps : { posteId, contenu } — posteId est le poste de l'auteur connecté. */
    @PostMapping
    public ResponseEntity<?> envoyer(HttpServletRequest requete, @RequestBody Map<String, String> corps) {
        try {
            politiqueAcces.exiger(requete, PolitiqueAcces.POSTES, "POST /api/bureau/messages");
            return ResponseEntity.status(HttpStatus.CREATED).body(messagerie.envoyer(corps.get("posteId"), corps.get("contenu")));
        } catch (PolitiqueAcces.AccesRefuseException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("success", false, "message", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return Reponses.erreur(e);
        }
    }
}
