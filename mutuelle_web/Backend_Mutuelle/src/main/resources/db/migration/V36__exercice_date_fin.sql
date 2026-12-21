-- =====================================================================
-- V36 — Date de fin prévue de l'exercice (§3.14)
-- Fixée à la création ; l'exercice ne peut pas être clôturé avant.
-- NULL pour les exercices créés avant cette migration (aucune contrainte).
-- =====================================================================

ALTER TABLE exercices ADD COLUMN date_fin_prevue DATETIME NULL;
