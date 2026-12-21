package com.mutuelle.api.controller;

import org.springframework.http.ResponseEntity;

import java.util.LinkedHashMap;
import java.util.Map;

/** Réponse d'erreur métier au format lu par le frontend : { success: false, message }. */
final class Reponses {
    private Reponses() {}

    static ResponseEntity<Map<String, Object>> erreur(RuntimeException e) {
        Map<String, Object> corps = new LinkedHashMap<>();
        corps.put("success", false);
        corps.put("message", e.getMessage());
        return ResponseEntity.badRequest().body(corps);
    }
}
