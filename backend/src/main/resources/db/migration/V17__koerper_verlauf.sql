-- Körpergewicht-Verlauf und Fortschrittsfotos (Profilseite). Je Nutzer und Tag höchstens ein Eintrag:
-- ein neuer Eintrag am selben Tag ersetzt den alten (das zuletzt gewählte Foto bleibt).
CREATE TABLE koerpergewicht (
    nutzer_id   BIGINT       NOT NULL REFERENCES nutzer (id) ON DELETE CASCADE,
    datum       DATE         NOT NULL,
    gewicht_kg  NUMERIC(4,1) NOT NULL CHECK (gewicht_kg BETWEEN 30 AND 250),
    erstellt_am TIMESTAMP WITH TIME ZONE NOT NULL,
    PRIMARY KEY (nutzer_id, datum)
);

-- bild: im Browser verkleinert (höchstens 1080 px, JPEG); vorschau: kleines Bild fürs Album
CREATE TABLE fortschrittsfoto (
    nutzer_id   BIGINT NOT NULL REFERENCES nutzer (id) ON DELETE CASCADE,
    datum       DATE   NOT NULL,
    bild        BYTEA  NOT NULL,
    vorschau    BYTEA  NOT NULL,
    erstellt_am TIMESTAMP WITH TIME ZONE NOT NULL,
    PRIMARY KEY (nutzer_id, datum)
);

ALTER TABLE nutzer_einstellung ADD COLUMN zielgewicht_kg NUMERIC(4,1)
    CHECK (zielgewicht_kg IS NULL OR zielgewicht_kg BETWEEN 30 AND 250);
-- Design der App; vorerst gibt es nur das Standarddesign, weitere folgen
ALTER TABLE nutzer_einstellung ADD COLUMN design VARCHAR(20) NOT NULL DEFAULT 'night-lime';
