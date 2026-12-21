-- V30: Übungskatalog im Admin pflegen.
-- aktiv = FALSE blendet eine Übung für neue Pläne, Alternativen und den Katalog aus; bestehende Pläne und
-- Ergebnisse bleiben lesbar. ziel_text: Ziel einer Protokollzeile, wenn es keine Konto-Nummer ist (z. B. Übungs-ID).
ALTER TABLE uebung ADD COLUMN aktiv BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE admin_protokoll ADD COLUMN ziel_text VARCHAR(40);
