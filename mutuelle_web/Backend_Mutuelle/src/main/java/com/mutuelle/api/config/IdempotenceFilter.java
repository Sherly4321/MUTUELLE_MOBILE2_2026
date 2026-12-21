package com.mutuelle.api.config;

import com.mutuelle.api.entity.RequeteTraitee;
import com.mutuelle.api.repository.RequeteTraiteeRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.annotation.Order;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Idempotence des écritures (application « hors ligne d'abord »).
 *
 * <p>Une écriture (POST, PUT, PATCH, DELETE) qui porte l'en-tête {@code X-Idempotency-Key}
 * n'est exécutée qu'une fois : si la même clé revient (rejeu après une coupure réseau),
 * la réponse enregistrée la première fois est renvoyée, sans refaire l'opération.
 * Seules les réponses 2xx sont mémorisées : une demande refusée peut être corrigée et renvoyée.</p>
 */
@Component
// Après la chaîne Spring Security (ordre -100), pour que les en-têtes CORS accompagnent aussi un rejeu.
@Order(0)
@Slf4j
public class IdempotenceFilter extends OncePerRequestFilter {

    public static final String ENTETE = "X-Idempotency-Key";
    private static final Pattern CLE_VALIDE = Pattern.compile("^[A-Za-z0-9._:-]{8,80}$");
    private static final int TAILLE_MAX = 1_000_000;

    /** Clés en cours de traitement : un second envoi simultané attend la fin du premier. */
    private final ConcurrentHashMap<String, Object> enCours = new ConcurrentHashMap<>();

    @Autowired private RequeteTraiteeRepository repository;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String m = request.getMethod();
        return request.getHeader(ENTETE) == null
                || !("POST".equals(m) || "PUT".equals(m) || "PATCH".equals(m) || "DELETE".equals(m));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String cle = request.getHeader(ENTETE).trim();
        if (!CLE_VALIDE.matcher(cle).matches()) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"success\":false,\"message\":\"Clé d'idempotence invalide.\"}");
            return;
        }
        Object verrou = enCours.computeIfAbsent(cle, k -> new Object());
        try {
            synchronized (verrou) {
                Optional<RequeteTraitee> deja = repository.findById(cle);
                if (deja.isPresent()) {
                    rejouer(deja.get(), response);
                    return;
                }
                ContentCachingResponseWrapper copie = new ContentCachingResponseWrapper(response);
                chain.doFilter(request, copie);
                int statut = copie.getStatus();
                if (statut >= 200 && statut < 300) {
                    byte[] corps = copie.getContentAsByteArray();
                    try {
                        repository.save(RequeteTraitee.builder()
                                .cle(cle)
                                .methode(request.getMethod())
                                .chemin(tronquer(request.getRequestURI(), 255))
                                .statutHttp(statut)
                                .reponse(corps.length <= TAILLE_MAX ? new String(corps, StandardCharsets.UTF_8) : null)
                                .dateTraitement(LocalDateTime.now())
                                .build());
                    } catch (RuntimeException e) {
                        log.warn("[IDEMPOTENCE] Réponse non mémorisée pour la clé {} : {}", cle, e.getMessage());
                    }
                }
                copie.copyBodyToResponse();
            }
        } finally {
            enCours.remove(cle);
        }
    }

    private void rejouer(RequeteTraitee r, HttpServletResponse response) throws IOException {
        log.info("[IDEMPOTENCE] Rejeu de {} {} (clé déjà traitée) : réponse d'origine renvoyée.", r.getMethode(), r.getChemin());
        response.setStatus(r.getStatutHttp());
        response.setHeader("X-Idempotency-Replayed", "true");
        response.setContentType("application/json;charset=UTF-8");
        if (r.getReponse() != null) {
            response.getWriter().write(r.getReponse());
        }
    }

    /** Les clés de plus de 30 jours sont oubliées (une file hors ligne ne dure pas si longtemps). */
    @Scheduled(cron = "0 30 3 * * *")
    public void purger() {
        int n = repository.purger(LocalDateTime.now().minusDays(30));
        if (n > 0) {
            log.info("[IDEMPOTENCE] {} clé(s) ancienne(s) supprimée(s).", n);
        }
    }

    private static String tronquer(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }
}
