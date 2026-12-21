-- =====================================================================
-- V37 — Demande d'adhésion en ligne et parrainage (Bilan réunion §3.11)
-- Le candidat remplit un formulaire public ; la demande est validée ou
-- rejetée par le secrétaire général. Un membre peut avoir un parrain.
-- =====================================================================

ALTER TABLE membres ADD COLUMN parrain_id VARCHAR(36) NULL;
ALTER TABLE membres ADD CONSTRAINT fk_membres_parrain FOREIGN KEY (parrain_id) REFERENCES membres(id)
    ON DELETE SET NULL ON UPDATE CASCADE;

CREATE TABLE demandes_adhesion (
    id               VARCHAR(36)  NOT NULL,
    nom              VARCHAR(255) NOT NULL,
    prenom           VARCHAR(255)     NULL,
    couriel          VARCHAR(255) NOT NULL,
    telephone        VARCHAR(30)  NOT NULL,
    message          VARCHAR(500)     NULL,
    parrain_id       VARCHAR(36)      NULL,
    statut           VARCHAR(20)  NOT NULL DEFAULT 'EN_ATTENTE',
    motif_rejet      VARCHAR(500)     NULL,
    membre_id        VARCHAR(36)      NULL,
    date_demande     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    date_traitement  DATETIME         NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_adhesions_parrain FOREIGN KEY (parrain_id) REFERENCES membres(id)
        ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_adhesions_membre FOREIGN KEY (membre_id) REFERENCES membres(id)
        ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT chk_adhesions_statut CHECK (statut IN ('EN_ATTENTE', 'VALIDEE', 'REJETEE'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_adhesions_statut ON demandes_adhesion (statut, date_demande);
