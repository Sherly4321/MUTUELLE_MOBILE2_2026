package com.mutuelle.api.controller;

import com.mutuelle.api.config.PolitiqueAcces;
import com.mutuelle.api.service.document.DocumentMutuelle;
import com.mutuelle.api.service.document.DocumentService;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Documents de la mutuelle en PDF :
 * GET /api/documents/{type}?format=pdf&… — téléchargement.
 * Types : bilan-membres (exerciceId), bilan ou bilan-caisses (portee, id), historique (exerciceId, sessionId, sens), releve (membreId),
 * membres, suivi-annuel (exerciceId).
 */
@RestController
@RequestMapping("/api/documents")
public class DocumentController {

    @Autowired private DocumentService service;
    @Autowired private PolitiqueAcces politiqueAcces;

    @GetMapping("/{type}")
    public ResponseEntity<?> telecharger(HttpServletRequest requete,
                                         @PathVariable String type,
                                         @RequestParam(required = false) String format,
                                         @RequestParam(required = false) String portee,
                                         @RequestParam(required = false) String id,
                                         @RequestParam(required = false) String exerciceId,
                                         @RequestParam(required = false) String sessionId,
                                         @RequestParam(required = false) String sens,
                                         @RequestParam(required = false) String membreId) {
        try {
            DocumentService.Format f = DocumentService.format(format);
            DocumentMutuelle doc = switch (type) {
                case "bilan-membres" -> { exiger(requete, type); yield service.bilanMembres(exerciceId); }
                case "bilan", "bilan-caisses" -> { exiger(requete, type); yield service.bilan(portee != null ? portee : "global", id != null ? id : "global"); }
                case "historique" -> { exiger(requete, type); yield service.historique(exerciceId, sessionId, sens); }
                case "membres" -> { exiger(requete, type); yield service.membres(); }
                case "suivi-annuel" -> { exiger(requete, type); yield service.suiviAnnuel(exerciceId); }
                case "releve" -> {
                    politiqueAcces.exigerPerimetreMembre(requete, membreId, "GET /api/documents/releve");
                    if (membreId == null || membreId.isBlank()) throw new IllegalArgumentException("Indiquez le membre.");
                    yield service.releve(membreId);
                }
                default -> throw new IllegalArgumentException("Document inconnu : " + type);
            };
            DocumentService.Fichier fichier = service.rendre(doc, f);
            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType(fichier.typeMime()))
                    .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                            .filename(fichier.nom(), StandardCharsets.UTF_8).build().toString())
                    .body(fichier.contenu());
        } catch (PolitiqueAcces.AccesRefuseException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage() != null ? e.getMessage() : "Requête invalide."));
        }
    }

    private void exiger(HttpServletRequest requete, String type) {
        politiqueAcces.exiger(requete, PolitiqueAcces.POSTES, "GET /api/documents/" + type);
    }
}
