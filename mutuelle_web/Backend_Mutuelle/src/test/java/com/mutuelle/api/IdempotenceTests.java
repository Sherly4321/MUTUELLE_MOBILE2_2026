package com.mutuelle.api;

import com.mutuelle.api.config.IdempotenceFilter;
import com.mutuelle.api.repository.RequeteTraiteeRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** Rejeu d'une écriture faite hors ligne : exécutée une seule fois (lot 8, hors ligne d'abord). */
@SpringBootTest
class IdempotenceTests {

    @Autowired private IdempotenceFilter filtre;
    @Autowired private RequeteTraiteeRepository repository;

    @AfterEach
    void nettoyer() {
        repository.deleteAll();
    }

    private MockHttpServletResponse envoyer(String cle, AtomicInteger executions, int statut) throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/versements/epargne");
        if (cle != null) {
            req.addHeader(IdempotenceFilter.ENTETE, cle);
        }
        MockHttpServletResponse res = new MockHttpServletResponse();
        filtre.doFilter(req, res, (rq, rs) -> {
            int n = executions.incrementAndGet();
            ((jakarta.servlet.http.HttpServletResponse) rs).setStatus(statut);
            rs.setContentType("application/json");
            rs.getWriter().write("{\"execution\":" + n + "}");
        });
        return res;
    }

    @Test
    @DisplayName("Une même clé n'exécute l'écriture qu'une fois et renvoie la première réponse")
    void rejeuSansDoublon() throws Exception {
        AtomicInteger executions = new AtomicInteger();
        MockHttpServletResponse r1 = envoyer("hors-ligne-0001", executions, 201);
        MockHttpServletResponse r2 = envoyer("hors-ligne-0001", executions, 201);
        assertEquals(1, executions.get());
        assertEquals(201, r2.getStatus());
        assertEquals(r1.getContentAsString(), r2.getContentAsString());
        assertEquals("true", r2.getHeader("X-Idempotency-Replayed"));

        envoyer("hors-ligne-0002", executions, 201);
        assertEquals(2, executions.get(), "Une autre clé est une autre opération.");
        envoyer(null, executions, 201);
        envoyer(null, executions, 201);
        assertEquals(4, executions.get(), "Sans clé, comportement inchangé.");
    }

    @Test
    @DisplayName("Une écriture refusée n'est pas mémorisée : elle peut être renvoyée")
    void refusNonMemorise() throws Exception {
        AtomicInteger executions = new AtomicInteger();
        envoyer("hors-ligne-0003", executions, 400);
        envoyer("hors-ligne-0003", executions, 400);
        assertEquals(2, executions.get());
        assertEquals(400, envoyer("x", executions, 201).getStatus(), "Clé trop courte refusée.");
    }
}
