-- V6 : une dépense peut être payée avec l'argent du tiroir-caisse ou autrement (virement, Mobile Money...).
-- Seules les dépenses « payées avec la caisse » doivent être déduites de l'argent attendu dans le tiroir.
-- Les dépenses déjà saisies gardent l'ancien comportement (TRUE) pour ne pas changer les clôtures passées.
ALTER TABLE expenses ADD COLUMN paid_from_cash BOOLEAN NOT NULL DEFAULT TRUE;
