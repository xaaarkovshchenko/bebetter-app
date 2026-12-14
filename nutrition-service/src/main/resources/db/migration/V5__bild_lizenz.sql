-- V5: Fotos kommen jetzt von Openverse (Creative Commons). Lizenz und Lizenz-Link je Bild speichern,
-- damit die Namensnennung (Fotograf, Quelle, Lizenz) vollständig angezeigt werden kann.
ALTER TABLE gericht_bild ADD COLUMN lizenz VARCHAR(40);
ALTER TABLE gericht_bild ADD COLUMN lizenz_url VARCHAR(300);
ALTER TABLE plan_mahlzeit ADD COLUMN bild_lizenz VARCHAR(40);
ALTER TABLE plan_mahlzeit ADD COLUMN bild_lizenz_url VARCHAR(300);
