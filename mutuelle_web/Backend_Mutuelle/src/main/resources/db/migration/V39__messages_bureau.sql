-- =====================================================================
-- V39 — Messagerie du bureau (Bilan réunion §3.12)
-- Les membres du bureau (titulaires d'un poste) échangent à distance.
-- =====================================================================

CREATE TABLE messages_bureau (
    id            VARCHAR(36)   NOT NULL,
    poste_id      VARCHAR(36)   NOT NULL,
    contenu       VARCHAR(2000) NOT NULL,
    date_envoi    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_messages_bureau_poste FOREIGN KEY (poste_id) REFERENCES postes(id)
        ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_messages_bureau_date ON messages_bureau (date_envoi);
