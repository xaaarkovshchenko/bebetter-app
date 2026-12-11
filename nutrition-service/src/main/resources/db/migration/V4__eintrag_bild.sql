-- V4: Bild im Tagebuch. Foto-Einträge behalten nur ein kleines Vorschaubild (vom Browser verkleinert,
-- höchstens 40 KB), Einträge aus Meal ideas übernehmen die Adresse des Beispielfotos.
ALTER TABLE mahlzeit_eintrag ADD COLUMN vorschau BYTEA;
ALTER TABLE mahlzeit_eintrag ADD COLUMN bild_url VARCHAR(500);
