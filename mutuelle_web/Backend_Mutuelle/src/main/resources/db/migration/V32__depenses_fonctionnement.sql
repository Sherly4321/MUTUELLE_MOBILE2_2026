-- =====================================================================
-- V32 — Dépenses de fonctionnement (Bilan réunion §3.1, §3.2)
-- Agapé, prime annuelle du bureau et autres dépenses de fonctionnement,
-- imputées à la caisse d'inscription. Elles alimentent le calcul du
-- renflouement annuel (part « caisse d'inscription »).
-- =====================================================================

CREATE TABLE depenses (
    id            VARCHAR(36)    NOT NULL,
    exercice_id   VARCHAR(36)    NOT NULL,
    nature        VARCHAR(30)    NOT NULL,
    montant       DECIMAL(15, 2) NOT NULL,
    libelle       VARCHAR(255)       NULL,
    date_depense  DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_depenses_exercice FOREIGN KEY (exercice_id) REFERENCES exercices(id)
        ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT chk_depenses_montant CHECK (montant > 0.00),
    CONSTRAINT chk_depenses_nature CHECK (nature IN ('AGAPE', 'PRIME_BUREAU', 'AUTRE_FONCTIONNEMENT'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_depenses_exercice ON depenses (exercice_id);

-- Nouveau type d'écriture au journal.
ALTER TABLE operations DROP CHECK chk_operations_type;
ALTER TABLE operations ADD CONSTRAINT chk_operations_type CHECK (
    type_operation IN (
        'INSCRIPTION', 'SOLIDARITE', 'EPARGNE', 'RETRAIT', 'PRET', 'REMBOURSEMENT',
        'AIDE', 'AGAPE', 'INTERET', 'PENALITE', 'RENFLOUEMENT', 'DEPENSE_FONCTIONNEMENT'
    )
);
