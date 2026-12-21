package com.mutuelle.api.controller;

import com.mutuelle.api.service.AssistantService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** Assistant de la mutuelle (Bilan réunion §3.13), sans service externe. */
@RestController
@RequestMapping("/api/assistant")
@CrossOrigin(origins = "*")
public class AssistantController {

    @Autowired private AssistantService assistantService;

    @GetMapping("/etat")
    public ResponseEntity<?> etat() {
        return ResponseEntity.ok(Map.of(
                "disponible", true,
                "mode", "regles",
                "suggestions", AssistantService.SUGGESTIONS));
    }

    /** Corps : { message, membreId? } — membreId : membre connecté, pour une réponse personnalisée. */
    @PostMapping("/message")
    public ResponseEntity<?> message(@RequestBody Map<String, String> corps) {
        try {
            return ResponseEntity.ok(assistantService.repondre(corps.get("message"), corps.get("membreId")));
        } catch (IllegalArgumentException e) {
            return Reponses.erreur(e);
        }
    }
}
