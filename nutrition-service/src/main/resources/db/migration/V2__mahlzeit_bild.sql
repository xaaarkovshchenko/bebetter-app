-- V2: Beispielfoto je vorgeschlagenem Gericht (Pexels), optional
ALTER TABLE plan_mahlzeit ADD COLUMN bild_url VARCHAR(500);
ALTER TABLE plan_mahlzeit ADD COLUMN bild_fotograf VARCHAR(120);
ALTER TABLE plan_mahlzeit ADD COLUMN bild_quelle VARCHAR(500);
