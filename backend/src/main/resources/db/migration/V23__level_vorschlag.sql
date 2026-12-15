-- Vorschlag "Wechsel auf Fortgeschritten": Tag, an dem der Nutzer ihn zuletzt mit "Später" ausgeblendet hat.
-- Danach erscheint er frühestens 4 Wochen später wieder (falls die Regel dann noch zutrifft).
ALTER TABLE profil ADD COLUMN level_vorschlag_ausgeblendet DATE;
