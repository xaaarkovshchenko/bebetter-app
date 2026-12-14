-- Persönliche Einstellungen und Avatar je Nutzer (Profilseite).
-- avatar_vorlage: einer der gezeichneten Avatare der App; avatar_bild: eigenes, im Browser
-- verkleinertes Bild (höchstens 256 × 256, JPEG/PNG). Gesetzt ist höchstens eines von beiden.
CREATE TABLE nutzer_einstellung (
    nutzer_id       BIGINT PRIMARY KEY REFERENCES nutzer (id) ON DELETE CASCADE,
    einheit         VARCHAR(2)  NOT NULL DEFAULT 'kg' CHECK (einheit IN ('kg', 'lb')),
    avatar_vorlage  VARCHAR(20),
    avatar_bild     BYTEA,
    avatar_mime     VARCHAR(20),
    aktualisiert_am TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    CHECK (avatar_vorlage IS NULL OR avatar_bild IS NULL)
);
