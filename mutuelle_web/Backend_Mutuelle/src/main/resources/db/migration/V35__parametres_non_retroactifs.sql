-- =====================================================================
-- V35 — Conditions figées à l'adhésion et à l'emprunt (§3.5)
-- Un changement de taux ne s'applique qu'aux emprunts suivants ; un
-- changement du montant d'inscription qu'aux nouveaux membres.
-- =====================================================================

ALTER TABLE prets ADD COLUMN taux_interet DECIMAL(5, 4) NULL;
-- Emprunts existants : taux en vigueur aujourd'hui.
UPDATE prets SET taux_interet = (SELECT taux_interet_emprunts FROM parametres_generaux LIMIT 1);

ALTER TABLE membres ADD COLUMN montant_inscription_applique DECIMAL(15, 2) NULL;
