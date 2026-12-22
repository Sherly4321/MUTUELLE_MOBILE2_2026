-- Lot 10 : thème de la mutuelle, choisi par la secrétaire générale et appliqué à tous.
ALTER TABLE parametres_generaux ADD COLUMN theme_palette VARCHAR(30) NOT NULL DEFAULT 'orange';
ALTER TABLE parametres_generaux ADD COLUMN theme_primaire VARCHAR(7) NULL;
