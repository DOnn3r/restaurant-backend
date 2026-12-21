-- Une dépense payée avec la caisse peut venir du « reste de la veille » (fond de caisse) ou des ventes du jour.
-- Les dépenses existantes gardent l'ancien comportement (ventes du jour).
ALTER TABLE expenses ADD COLUMN from_float BOOLEAN NOT NULL DEFAULT FALSE;
