-- =====================================================================
-- V34 — Intérêts de l'épargne répartis chaque mois et capitalisés (§3.7)
-- Les 3 % retenus sur les emprunts s'accumulent dans interets_a_repartir,
-- puis sont répartis chaque mois entre les épargnants au prorata de leur
-- épargne. Seule la partie entière est créditée ; le reliquat reste dans
-- la caisse d'épargne. L'intérêt crédité est ajouté à l'épargne.
-- =====================================================================

ALTER TABLE parametres_generaux
    ADD COLUMN interets_a_repartir DECIMAL(15, 2) NOT NULL DEFAULT 0;

CREATE TABLE repartitions_interets (
    id                  VARCHAR(36)    NOT NULL,
    mois                CHAR(7)        NOT NULL,   -- AAAA-MM du mois réparti
    montant             DECIMAL(15, 2) NOT NULL,
    distribue           DECIMAL(15, 2) NOT NULL,
    reliquat            DECIMAL(15, 2) NOT NULL,
    nb_beneficiaires    INT            NOT NULL,
    date_repartition    DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_repartitions_mois UNIQUE (mois)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Capitalisation des intérêts déjà acquis : ils sont désormais comptés dans
-- l'épargne (la colonne interet garde le cumul, pour affichage « dont intérêts »).
-- L'argent correspondant est déjà dans la caisse d'épargne (seul le net des
-- emprunts en a été retiré) : la caisse ne change pas.
UPDATE membres SET epargne = epargne + interet WHERE interet > 0;
