-- =====================================================================
-- V33 — Renflouement annuel ventilé (Bilan réunion §3.1, §3.2)
-- À la clôture d'un exercice : dépenses d'assistance → part solidarité ;
-- agapé + prime du bureau + autres dépenses → part inscription ; chaque
-- total est divisé par le nombre de membres à jour. Aucune pénalité.
-- =====================================================================

CREATE TABLE renflouements (
    id                VARCHAR(36)    NOT NULL,
    membre_id         VARCHAR(36)    NOT NULL,
    exercice_id       VARCHAR(36)    NOT NULL,
    part_solidarite   DECIMAL(15, 2) NOT NULL DEFAULT 0,
    part_inscription  DECIMAL(15, 2) NOT NULL DEFAULT 0,
    paye_solidarite   DECIMAL(15, 2) NOT NULL DEFAULT 0,
    paye_inscription  DECIMAL(15, 2) NOT NULL DEFAULT 0,
    date_calcul       DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_renflouements_membre FOREIGN KEY (membre_id) REFERENCES membres(id)
        ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_renflouements_exercice FOREIGN KEY (exercice_id) REFERENCES exercices(id)
        ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT uk_renflouements_membre_exercice UNIQUE (membre_id, exercice_id),
    CONSTRAINT chk_renfl_montants CHECK (part_solidarite >= 0 AND part_inscription >= 0
        AND paye_solidarite >= 0 AND paye_inscription >= 0
        AND paye_solidarite <= part_solidarite AND paye_inscription <= part_inscription)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Reste dû de renflouement, tenu à jour par l'application (somme des restes de la table).
ALTER TABLE membres ADD COLUMN dette_renflouement DECIMAL(15, 2) NOT NULL DEFAULT 0;

-- Paiement de renflouement par versement (validé par le trésorier).
ALTER TABLE versements DROP CHECK chk_versements_raison;
ALTER TABLE versements ADD CONSTRAINT chk_versements_raison
    CHECK (raison IN ('inscription', 'epargne', 'solidarite', 'remboursement', 'renflouement'));
