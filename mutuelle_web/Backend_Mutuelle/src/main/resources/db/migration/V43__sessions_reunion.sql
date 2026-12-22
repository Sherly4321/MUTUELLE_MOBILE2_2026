-- Lot 11 : sessions (réunions mensuelles) de chaque exercice, paramétrées par la secrétaire générale.
CREATE TABLE sessions (
    id            VARCHAR(36)  NOT NULL,
    exercice_id   VARCHAR(36)  NOT NULL,
    numero        INT          NOT NULL,
    date_session  DATETIME     NOT NULL,
    lieu          VARCHAR(150) NULL,
    statut        VARCHAR(10)  NOT NULL DEFAULT 'PREVUE',
    notes         VARCHAR(1000) NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_sessions_exercice FOREIGN KEY (exercice_id) REFERENCES exercices (id) ON DELETE CASCADE,
    CONSTRAINT uq_sessions_numero UNIQUE (exercice_id, numero),
    CONSTRAINT ck_sessions_statut CHECK (statut IN ('PREVUE', 'TENUE', 'ANNULEE')),
    INDEX idx_sessions_date (exercice_id, date_session)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Les écritures du journal sont rattachées à la session de leur mois.
ALTER TABLE operations
    ADD CONSTRAINT fk_operations_session FOREIGN KEY (session_id) REFERENCES sessions (id) ON DELETE SET NULL;
