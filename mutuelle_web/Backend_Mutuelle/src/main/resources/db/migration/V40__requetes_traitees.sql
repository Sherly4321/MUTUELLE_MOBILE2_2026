-- =====================================================================
-- V40 — Idempotence des écritures (application hors ligne d'abord)
-- Une opération faite hors ligne est rejouée au retour du réseau avec
-- la même clé X-Idempotency-Key : la première réponse est conservée et
-- renvoyée telle quelle, l'opération n'est jamais exécutée deux fois.
-- =====================================================================

CREATE TABLE requetes_traitees (
    cle             VARCHAR(80)  NOT NULL,
    methode         VARCHAR(10)  NOT NULL,
    chemin          VARCHAR(255) NOT NULL,
    statut_http     INT          NOT NULL,
    reponse         MEDIUMTEXT       NULL,
    date_traitement DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (cle)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_requetes_traitees_date ON requetes_traitees (date_traitement);
