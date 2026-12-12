-- V3: Beispielfotos von Pixabay werden einmal geladen und hier gespeichert
-- (Pixabay erlaubt kein dauerhaftes Direktverlinken). Ein Bild je Suchbegriff.
CREATE TABLE gericht_bild (
    id           BIGSERIAL PRIMARY KEY,
    suchbegriff  VARCHAR(120) NOT NULL UNIQUE,
    daten        BYTEA NOT NULL,
    mime         VARCHAR(20) NOT NULL,
    fotograf     VARCHAR(120) NOT NULL,
    quelle       VARCHAR(500) NOT NULL,
    geladen_am   TIMESTAMP WITH TIME ZONE NOT NULL
);
