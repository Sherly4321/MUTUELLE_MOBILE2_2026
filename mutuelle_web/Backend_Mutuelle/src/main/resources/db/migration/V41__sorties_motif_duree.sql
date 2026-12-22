-- Lot 9 : demandes faites par le membre lui-même (motif et durée souhaitée de l'emprunt).
ALTER TABLE sorties ADD COLUMN motif VARCHAR(500) NULL;
ALTER TABLE sorties ADD COLUMN duree_mois INT NULL;
