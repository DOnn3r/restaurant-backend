-- Fond de caisse laissé dans le tiroir pour le lendemain (NULL = tout ce qui a été compté reste).
ALTER TABLE cash_closures ADD COLUMN kept_float NUMERIC(12, 2);
